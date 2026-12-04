from typing import Annotated

from pydantic import BaseModel, ConfigDict, StringConstraints

from app.schemas import ORMModel, UtcDatetime


class ComplaintCreate(BaseModel):
    model_config = ConfigDict(extra="forbid")

    reason: str
    comment: Annotated[str, StringConstraints(pattern=r"^[^\x00]*$")] | None = None


class ComplaintOut(ORMModel):
    id: int
    reporter_id: int
    ad_id: int
    reason: str
    comment: str | None
    status: str
    created_at: UtcDatetime
