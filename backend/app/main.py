import logging

from fastapi import APIRouter, FastAPI
from fastapi.middleware.cors import CORSMiddleware
from sqlalchemy import text

from app.api.deps import DbSession
from app.api.routes import ads, auth, chats, dictionaries, users
from app.core.config import settings
from app.core.errors import register_error_handlers
from app.media import router as media_router

logger = logging.getLogger(__name__)
if settings.jwt_secret in ("change-me", "dev-secret-change-me", ""):
    logger.warning("Используется небезопасный JWT_SECRET по умолчанию — задайте его в .env")

app = FastAPI(
    title=settings.app_name,
    version="0.2.0",
    description="API мобильного приложения «Барахолка Политех». Контракт: Rest_api_mvp (issue #3).",
)
if settings.cors_origins:
    app.add_middleware(
        CORSMiddleware,
        allow_origins=settings.cors_origins,
        allow_credentials=True,
        allow_methods=["*"],
        allow_headers=["*"],
    )
register_error_handlers(app)

api = APIRouter(prefix="/api/v1")
api.include_router(auth.router)
api.include_router(dictionaries.router)
api.include_router(chats.router)
api.include_router(ads.router)
api.include_router(users.router)


@api.get("/health", tags=["Служебное"])
def health(db: DbSession) -> dict[str, str]:
    db.execute(text("SELECT 1"))
    return {"status": "ok", "database": "ok"}


app.include_router(api)
app.include_router(media_router)
