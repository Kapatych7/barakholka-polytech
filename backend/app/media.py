import re
from pathlib import Path

from fastapi import APIRouter, Request
from fastapi.responses import FileResponse

from app.core.config import settings
from app.core.errors import AppError

router = APIRouter(include_in_schema=False)
AD_MEDIA_PREFIX = "/media/ads"
IMAGE_FILENAME = re.compile(r"[0-9a-f]{32}\.(?P<ext>jpg|png|webp)")
MEDIA_TYPES = {"jpg": "image/jpeg", "png": "image/png", "webp": "image/webp"}


def image_path(ad_id: int, filename: str) -> Path:
    return settings.media_dir / "ads" / str(ad_id) / filename


def stored_image_path(ad_id: int, url: str) -> Path | None:
    prefix = f"{AD_MEDIA_PREFIX}/{ad_id}/"
    filename = url.removeprefix(prefix)
    if filename != url and IMAGE_FILENAME.fullmatch(filename):
        return image_path(ad_id, filename)
    return None


def public_image_url(request: Request, url: str | None) -> str | None:
    if url is not None and url.startswith(f"{AD_MEDIA_PREFIX}/"):
        return f"{str(request.base_url).rstrip('/')}{url}"
    return url


@router.get(AD_MEDIA_PREFIX + "/{ad_id}/{filename}")
def serve_image(ad_id: int, filename: str) -> FileResponse:
    match = IMAGE_FILENAME.fullmatch(filename)
    if not match:
        raise AppError(404, "IMAGE_NOT_FOUND", "Фотография не найдена")
    path = image_path(ad_id, filename)
    if not path.is_file():
        raise AppError(404, "IMAGE_NOT_FOUND", "Фотография не найдена")
    return FileResponse(
        path,
        media_type=MEDIA_TYPES[match["ext"]],
        headers={
            "X-Content-Type-Options": "nosniff",
            "Cache-Control": "public, max-age=31536000, immutable",
        },
    )
