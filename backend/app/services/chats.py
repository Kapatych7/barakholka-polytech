from sqlalchemy import case, func, or_, select, true, tuple_, update
from sqlalchemy.dialects.postgresql import insert
from sqlalchemy.orm import Session

from app.core.errors import AppError
from app.models import Advertisement, Chat, Message, User
from app.services.ads import count_and_page


def open_chat(db: Session, ad_id: int, buyer_id: int) -> tuple[Chat, int, bool]:
    ad = db.scalar(select(Advertisement).where(Advertisement.id == ad_id).with_for_update(read=True))
    if ad is None:
        raise AppError(404, "AD_NOT_FOUND", "Объявление не найдено")
    if ad.user_id == buyer_id:
        raise AppError(403, "CANNOT_CHAT_WITH_SELF", "Нельзя открыть чат по своему объявлению")

    existing_chat = select(Chat).where(Chat.ad_id == ad.id, Chat.buyer_id == buyer_id)
    chat = db.scalar(existing_chat)
    if chat is not None:
        return chat, ad.user_id, False
    if ad.status != "active":
        raise AppError(409, "AD_NOT_ACTIVE", "Новый чат можно открыть только по активному объявлению")

    chat = db.scalar(
        insert(Chat)
        .values(ad_id=ad.id, buyer_id=buyer_id)
        .on_conflict_do_nothing(constraint="uq_chats_ad_buyer")
        .returning(Chat)
    )
    created = chat is not None
    if chat is None:
        # После конкурирующей вставки новый запрос видит зафиксированную запись.
        chat = db.execute(existing_chat).scalar_one()
    db.commit()
    return chat, ad.user_id, created


def get_chat(db: Session, chat_id: int, user_id: int, *, lock_ad: bool = False) -> tuple[Chat, Advertisement]:
    query = select(Chat, Advertisement).join(Advertisement, Chat.ad_id == Advertisement.id)
    query = query.where(Chat.id == chat_id)
    if lock_ad:
        query = query.with_for_update(of=Advertisement, read=True)
    row = db.execute(query).one_or_none()
    if row is None:
        raise AppError(404, "CHAT_NOT_FOUND", "Чат не найден")
    chat, ad = row
    if user_id not in (chat.buyer_id, ad.user_id):
        raise AppError(403, "CHAT_ACCESS_DENIED", "Вы не являетесь участником чата")
    return chat, ad


def _unread_messages(chat_id, user_id: int):
    return (Message.chat_id == chat_id, Message.sender_id != user_id, Message.is_read.is_(False))


def list_chats(db: Session, user_id: int, limit: int, offset: int) -> dict:
    participant = or_(Chat.buyer_id == user_id, Advertisement.user_id == user_id)
    total = db.scalar(
        select(func.count())
        .select_from(Chat)
        .join(Advertisement, Chat.ad_id == Advertisement.id)
        .where(participant)
    )
    last = (
        select(Message.text, Message.created_at)
        .where(Message.chat_id == Chat.id)
        .order_by(Message.created_at.desc(), Message.id.desc())
        .limit(1)
        .correlate(Chat)
        .lateral()
    )
    unread_count = (
        select(func.count()).where(*_unread_messages(Chat.id, user_id)).correlate(Chat).scalar_subquery()
    )
    interlocutor_id = case((Chat.buyer_id == user_id, Advertisement.user_id), else_=Chat.buyer_id)
    query = (
        select(Chat, Advertisement.title, User, last.c.text, last.c.created_at, unread_count)
        .join_from(Chat, Advertisement, Chat.ad_id == Advertisement.id)
        .join(User, User.id == interlocutor_id)
        .outerjoin(last, true())
        .where(participant)
        .order_by(func.coalesce(last.c.created_at, Chat.created_at).desc(), Chat.id.desc())
        .limit(limit)
        .offset(offset)
    )
    items = [
        {
            "id": chat.id,
            "ad_id": chat.ad_id,
            "ad_title": title,
            "interlocutor": interlocutor,
            "last_message": {"text": text, "created_at": created_at} if created_at is not None else None,
            "unread_count": unread,
        }
        for chat, title, interlocutor, text, created_at, unread in db.execute(query)
    ]
    return {"items": items, "pagination": {"limit": limit, "offset": offset, "total": total}}


def list_messages(db: Session, chat_id: int, user_id: int, limit: int, offset: int) -> dict:
    get_chat(db, chat_id, user_id)
    query = select(Message).where(Message.chat_id == chat_id)
    query = query.order_by(Message.created_at.desc(), Message.id.desc())
    rows, total = count_and_page(db, query, limit, offset)
    return {
        "items": [message for (message,) in rows],
        "pagination": {
            "limit": limit,
            "offset": offset,
            "total": total,
        },
    }


def send_message(db: Session, chat_id: int, user_id: int, text: str) -> Message:
    _, ad = get_chat(db, chat_id, user_id, lock_ad=True)
    if ad.status == "hidden":
        raise AppError(409, "CHAT_READ_ONLY", "В этот чат больше нельзя отправлять сообщения")
    if not text.strip():
        raise AppError(422, "EMPTY_MESSAGE", "Сообщение не должно быть пустым")

    message = Message(chat_id=chat_id, sender_id=user_id, text=text, is_read=False)
    db.add(message)
    db.commit()
    return message


def mark_read(db: Session, chat_id: int, user_id: int, last_read_message_id: int) -> int:
    get_chat(db, chat_id, user_id)
    boundary = db.scalar(
        select(Message).where(Message.id == last_read_message_id, Message.chat_id == chat_id)
    )
    if boundary is None:
        raise AppError(422, "INVALID_MESSAGE_ID", "Сообщение не найдено в этом чате")

    unread = _unread_messages(chat_id, user_id)
    db.execute(
        update(Message)
        .where(*unread, tuple_(Message.created_at, Message.id) <= (boundary.created_at, boundary.id))
        .values(is_read=True)
    )
    unread_count = db.scalar(select(func.count()).where(*unread))
    db.commit()
    return unread_count
