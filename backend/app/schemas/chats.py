from typing import Annotated

from pydantic import BaseModel, ConfigDict, StrictInt, StringConstraints

from app.schemas import ORMModel, Pagination, PersonOut, PriceOut, UtcDatetime


class ChatOut(ORMModel):
    id: int
    ad_id: int
    buyer_id: int
    seller_id: int
    created_at: UtcDatetime


class ChatAdOut(ORMModel):
    id: int
    title: str
    price: PriceOut
    status: str


class ChatDetail(BaseModel):
    id: int
    ad: ChatAdOut
    buyer: PersonOut
    seller: PersonOut
    created_at: UtcDatetime


class LastMessageOut(BaseModel):
    text: str
    created_at: UtcDatetime


class ChatListItem(BaseModel):
    id: int
    ad_id: int
    ad_title: str
    interlocutor: PersonOut
    last_message: LastMessageOut | None
    unread_count: int


class ChatPage(BaseModel):
    items: list[ChatListItem]
    pagination: Pagination


class MessageCreate(BaseModel):
    model_config = ConfigDict(extra="forbid")

    text: Annotated[str, StringConstraints(pattern=r"^[^\x00]*$")]


class MessageOut(ORMModel):
    id: int
    chat_id: int
    sender_id: int
    text: str
    created_at: UtcDatetime
    is_read: bool


class MessagePage(BaseModel):
    items: list[MessageOut]
    pagination: Pagination


class MarkRead(BaseModel):
    model_config = ConfigDict(extra="forbid")

    last_read_message_id: StrictInt


class ReadOut(BaseModel):
    chat_id: int
    last_read_message_id: int
    unread_count: int
