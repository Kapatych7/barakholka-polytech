import logging
from io import BytesIO
from uuid import uuid4

from fastapi import UploadFile
from PIL import Image
from sqlalchemy import select
from sqlalchemy.orm import Session

from app.core.errors import AppError
from app.media import AD_MEDIA_PREFIX, image_path, stored_image_path
from app.models import AdImage, User
from app.services.ads import EDITABLE_STATUSES, get_own_ad

logger = logging.getLogger(__name__)

MAX_FILE_SIZE = 10 * 1024 * 1024
MAX_IMAGES = 10
IMAGE_FORMATS = {
    "image/jpeg": ("JPEG", "jpg"),
    "image/png": ("PNG", "png"),
    "image/webp": ("WEBP", "webp"),
}


def _read_image(file: UploadFile) -> tuple[bytes, str]:
    if file.size is not None and file.size > MAX_FILE_SIZE:
        raise AppError(413, "FILE_TOO_LARGE", "Файл превышает 10 МБ")
    content = file.file.read(MAX_FILE_SIZE + 1)
    if len(content) > MAX_FILE_SIZE:
        raise AppError(413, "FILE_TOO_LARGE", "Файл превышает 10 МБ")

    unsupported = AppError(415, "UNSUPPORTED_FILE_TYPE", "Загрузите корректный файл JPEG, PNG или WebP")
    media_type = (file.content_type or "").split(";", 1)[0].strip().lower()
    image_format = IMAGE_FORMATS.get(media_type)
    if image_format is None:
        raise unsupported
    format_name, ext = image_format
    try:
        # Pillow определяет формат по содержимому. Разрешаем только формат из Content-Type.
        with Image.open(BytesIO(content), formats=[format_name]) as image:
            if Image.MAX_IMAGE_PIXELS is not None and image.width * image.height > Image.MAX_IMAGE_PIXELS:
                raise unsupported
            image.verify()
        with Image.open(BytesIO(content), formats=[format_name]) as image:
            image.load()
    except (Image.DecompressionBombError, OSError, SyntaxError, ValueError) as exc:
        raise unsupported from exc
    return content, ext


def _editable_images(db: Session, ad_id: int, user: User) -> list[AdImage]:
    ad = get_own_ad(db, ad_id, user, lock=True)
    if ad.status not in EDITABLE_STATUSES:
        raise AppError(
            409, "AD_NOT_EDITABLE", "Статус объявления запрещает редактирование", {"status": ad.status}
        )
    return list(db.scalars(select(AdImage).where(AdImage.ad_id == ad_id).order_by(AdImage.id)))


def _get_image(images: list[AdImage], image_id: int) -> AdImage:
    for image in images:
        if image.id == image_id:
            return image
    raise AppError(404, "IMAGE_NOT_FOUND", "Фотография не найдена")


def upload_image(db: Session, ad_id: int, user: User, file: UploadFile) -> AdImage:
    images = _editable_images(db, ad_id, user)
    if len(images) >= MAX_IMAGES:
        raise AppError(
            422, "IMAGE_LIMIT_EXCEEDED", "Достигнут лимит фотографий объявления", {"max_images": MAX_IMAGES}
        )

    content, ext = _read_image(file)
    filename = f"{uuid4().hex}.{ext}"
    path = image_path(ad_id, filename)
    image = AdImage(ad_id=ad_id, image_url=f"{AD_MEDIA_PREFIX}/{ad_id}/{filename}", is_main=not images)
    path.parent.mkdir(parents=True, exist_ok=True)
    try:
        path.write_bytes(content)
        db.add(image)
        db.commit()
    except Exception:
        db.rollback()
        path.unlink(missing_ok=True)
        raise
    return image


def delete_image(db: Session, ad_id: int, image_id: int, user: User) -> None:
    images = _editable_images(db, ad_id, user)
    image = _get_image(images, image_id)
    images.remove(image)
    if image.is_main and images:
        for index, remaining in enumerate(images):
            remaining.is_main = index == 0

    path = stored_image_path(ad_id, image.image_url)
    staged = None
    if path is not None:
        # Скрываем файл перед коммитом, а при откате возвращаем на место.
        target = path.with_name(f".{path.name}.deleted")
        try:
            path.rename(target)
        except FileNotFoundError:
            pass
        else:
            staged = target
    try:
        db.delete(image)
        db.commit()
    except Exception:
        db.rollback()
        if staged is not None:
            staged.rename(path)
        raise
    if staged is not None:
        try:
            staged.unlink()
        except OSError:
            logger.exception("Не удалось удалить временный файл %s", staged)


def set_main_image(db: Session, ad_id: int, image_id: int, user: User) -> AdImage:
    images = _editable_images(db, ad_id, user)
    selected = _get_image(images, image_id)
    for image in images:
        image.is_main = image.id == image_id
    db.commit()
    return selected
