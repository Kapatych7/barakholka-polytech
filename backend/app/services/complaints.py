from psycopg.errors import UniqueViolation
from sqlalchemy import select
from sqlalchemy.exc import IntegrityError
from sqlalchemy.orm import Session

from app.core.errors import AppError
from app.models import COMPLAINT_REASONS, Complaint, User
from app.schemas.complaints import ComplaintCreate
from app.services.ads import get_ad_for_viewer


def submit_complaint(db: Session, user: User, ad_id: int, data: ComplaintCreate) -> Complaint:
    ad = get_ad_for_viewer(db, ad_id, user)
    if user.id == ad.user_id:
        raise AppError(403, "CANNOT_REPORT_SELF", "Нельзя пожаловаться на своё объявление")
    if data.reason not in COMPLAINT_REASONS:
        raise AppError(422, "INVALID_REASON", "Неизвестная причина жалобы")

    duplicate = AppError(409, "DUPLICATE_COMPLAINT", "Вы уже пожаловались на это объявление")
    existing_id = db.scalar(select(Complaint.id).filter_by(reporter_id=user.id, ad_id=ad.id))
    if existing_id is not None:
        raise duplicate

    complaint = Complaint(
        reporter_id=user.id,
        ad_id=ad.id,
        reason=data.reason,
        comment=(data.comment or "").strip() or None,
        status="new",
        moderator_id=None,
    )
    db.add(complaint)
    try:
        db.commit()
    except IntegrityError as exc:
        db.rollback()
        if (
            isinstance(exc.orig, UniqueViolation)
            and exc.orig.diag.constraint_name == "uq_complaints_reporter_ad"
        ):
            raise duplicate from exc
        raise
    return complaint
