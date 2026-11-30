from fastapi import APIRouter, Request, UploadFile, status

from app.api.deps import CurrentUser, DbSession
from app.media import public_image_url
from app.models import AdImage
from app.schemas import AdImageOut
from app.services import images as svc

router = APIRouter(prefix="/{ad_id}/images", tags=["Фотографии"])


class SavedImageOut(AdImageOut):
    ad_id: int


def image_response(request: Request, image: AdImage) -> SavedImageOut:
    return SavedImageOut(
        id=image.id,
        ad_id=image.ad_id,
        image_url=public_image_url(request, image.image_url),
        is_main=image.is_main,
    )


@router.post(
    "",
    response_model=SavedImageOut,
    status_code=status.HTTP_201_CREATED,
    summary="Загрузка фотографии объявления",
)
def upload(ad_id: int, file: UploadFile, request: Request, db: DbSession, user: CurrentUser) -> SavedImageOut:
    return image_response(request, svc.upload_image(db, ad_id, user, file))


@router.delete("/{image_id}", status_code=status.HTTP_204_NO_CONTENT, summary="Удаление фотографии")
def delete(ad_id: int, image_id: int, db: DbSession, user: CurrentUser) -> None:
    svc.delete_image(db, ad_id, image_id, user)


@router.patch("/{image_id}/main", response_model=SavedImageOut, summary="Выбор главной фотографии")
def set_main(ad_id: int, image_id: int, request: Request, db: DbSession, user: CurrentUser) -> SavedImageOut:
    return image_response(request, svc.set_main_image(db, ad_id, image_id, user))
