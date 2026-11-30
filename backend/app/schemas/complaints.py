from pydantic import BaseModel, ConfigDict

from app.schemas import ORMModel, UtcDatetime


class ComplaintCreate(BaseModel):
    model_config = ConfigDict(extra="forbid")

    reason: str
    comment: str | None = None


class ComplaintOut(ORMModel):
    id: int
    reporter_id: int
    ad_id: int
    reason: str
    comment: str | None
    status: str
    created_at: UtcDatetime
