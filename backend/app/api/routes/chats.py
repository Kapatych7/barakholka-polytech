from typing import Annotated

from fastapi import APIRouter, Query, Response, status

from app.api.deps import CurrentUser, DbSession
from app.models import Message, User
from app.schemas.chats import (
    ChatDetail,
    ChatOut,
    ChatPage,
    MarkRead,
    MessageCreate,
    MessageOut,
    MessagePage,
    ReadOut,
)
from app.services import chats as svc

router = APIRouter(tags=["Чаты"])
Limit = Annotated[int, Query(ge=1, le=100)]
Offset = Annotated[int, Query(ge=0)]


@router.post(
    "/ads/{ad_id}/chats",
    response_model=ChatOut,
    status_code=status.HTTP_201_CREATED,
    responses={200: {"model": ChatOut, "description": "Чат уже существует"}},
    summary="Создание или открытие чата",
)
def open_chat(ad_id: int, response: Response, db: DbSession, user: CurrentUser) -> ChatOut:
    chat, seller_id, created = svc.open_chat(db, ad_id, user.id)
    if not created:
        response.status_code = status.HTTP_200_OK
    return ChatOut(
        id=chat.id, ad_id=chat.ad_id, buyer_id=chat.buyer_id, seller_id=seller_id, created_at=chat.created_at
    )


@router.get("/chats", response_model=ChatPage, summary="Список моих чатов")
def list_chats(db: DbSession, user: CurrentUser, limit: Limit = 20, offset: Offset = 0) -> dict:
    return svc.list_chats(db, user.id, limit, offset)


@router.get("/chats/{chat_id}", response_model=ChatDetail, summary="Информация о чате")
def chat_detail(chat_id: int, db: DbSession, user: CurrentUser) -> dict:
    chat, ad = svc.get_chat(db, chat_id, user.id)
    return {
        "id": chat.id,
        "ad": ad,
        "buyer": db.get(User, chat.buyer_id),
        "seller": db.get(User, ad.user_id),
        "created_at": chat.created_at,
    }


@router.get("/chats/{chat_id}/messages", response_model=MessagePage, summary="История сообщений")
def list_messages(
    chat_id: int, db: DbSession, user: CurrentUser, limit: Limit = 20, offset: Offset = 0
) -> dict:
    return svc.list_messages(db, chat_id, user.id, limit, offset)


@router.post(
    "/chats/{chat_id}/messages",
    response_model=MessageOut,
    status_code=status.HTTP_201_CREATED,
    summary="Отправка сообщения",
)
def send_message(chat_id: int, data: MessageCreate, db: DbSession, user: CurrentUser) -> Message:
    return svc.send_message(db, chat_id, user.id, data.text)


@router.patch("/chats/{chat_id}/read", response_model=ReadOut, summary="Отметка сообщений прочитанными")
def mark_read(chat_id: int, data: MarkRead, db: DbSession, user: CurrentUser) -> ReadOut:
    unread_count = svc.mark_read(db, chat_id, user.id, data.last_read_message_id)
    return ReadOut(chat_id=chat_id, last_read_message_id=data.last_read_message_id, unread_count=unread_count)
