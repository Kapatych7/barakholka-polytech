from concurrent.futures import ThreadPoolExecutor
from io import BytesIO

import pytest
from PIL import Image
from sqlalchemy import event, select

from app.core.config import settings
from app.db.session import SessionLocal
from app.models import AdImage, Advertisement
from tests.conftest import create_ad


@pytest.fixture
def media_root(tmp_path, monkeypatch):
    monkeypatch.setattr(settings, "media_dir", tmp_path)
    return tmp_path


@pytest.fixture
def image_url(client, user, media_root):
    ad = create_ad(client, user["headers"])
    return f"/api/v1/ads/{ad['id']}/images"


def image_file(image_format="PNG"):
    file = BytesIO()
    Image.new("RGB", (4, 4), "red").save(file, format=image_format)
    ext = "jpg" if image_format == "JPEG" else image_format.lower()
    return (f"test.{ext}", file.getvalue(), f"image/{image_format.lower()}")


def upload(client, image_url, user, file=None):
    return client.post(image_url, files={"file": file or image_file()}, headers=user["headers"])


@pytest.mark.parametrize("image_format", ["JPEG", "PNG", "WEBP"])
def test_upload_and_serve_image(client, user, image_url, media_root, image_format):
    file = image_file(image_format)
    response = upload(client, image_url, user, file)
    assert response.status_code == 201, response.text
    image = response.json()
    assert image["ad_id"] == int(image_url.split("/")[-2])
    assert image["is_main"] is True
    assert image["image_url"].startswith(f"http://testserver/media/ads/{image['ad_id']}/")
    assert client.get(image["image_url"]).content == file[1]
    assert client.get(image["image_url"]).headers["content-type"] == file[2]
    assert next(media_root.glob("ads/*/*")).read_bytes() == file[1]

    headers = user["headers"]
    detail = client.get(image_url.removesuffix("/images"), headers=headers).json()
    assert detail["images"] == [{k: image[k] for k in ("id", "image_url", "is_main")}]
    for url in ("/api/v1/ads", "/api/v1/users/me/ads"):
        item = client.get(url, headers=headers).json()["items"][0]
        assert item["main_image_url"] == image["image_url"]


def test_upload_accepts_content_type_with_params_and_case(client, user, image_url, media_root):
    name, content, _ = image_file("PNG")
    response = upload(client, image_url, user, (name, content, "IMAGE/PNG; charset=utf-8"))
    assert response.status_code == 201, response.text
    served = client.get(response.json()["image_url"])
    assert served.status_code == 200
    assert "immutable" in served.headers.get("cache-control", "")


def test_parallel_uploads_obey_limit_and_assign_one_main(client, user, image_url, media_root):
    file = image_file()
    with ThreadPoolExecutor(max_workers=5) as pool:
        responses = list(pool.map(lambda _: upload(client, image_url, user, file), range(11)))
    assert sorted(r.status_code for r in responses) == [201] * 10 + [422]
    created = [r.json() for r in responses if r.status_code == 201]
    assert sum(item["is_main"] for item in created) == 1
    assert len(list(media_root.glob("ads/*/*"))) == 10
    rejected = next(r.json()["error"] for r in responses if r.status_code == 422)
    assert rejected["code"] == "IMAGE_LIMIT_EXCEEDED"
    assert rejected["details"] == {"max_images": 10}


@pytest.mark.parametrize(
    ("file", "status", "code"),
    [
        (("file.png", b"x" * (10 * 1024 * 1024 + 1), "image/png"), 413, "FILE_TOO_LARGE"),
        (("file.gif", b"GIF89a", "image/gif"), 415, "UNSUPPORTED_FILE_TYPE"),
        (("file.jpg", b"not an image", "image/jpeg"), 415, "UNSUPPORTED_FILE_TYPE"),
        (("file.png", b"\x89PNG\r\n\x1a\n", "image/png"), 415, "UNSUPPORTED_FILE_TYPE"),
        (("file.jpg", image_file()[1], "image/jpeg"), 415, "UNSUPPORTED_FILE_TYPE"),
    ],
)
def test_upload_rejects_invalid_files(client, user, image_url, media_root, file, status, code):
    response = upload(client, image_url, user, file)
    assert response.status_code == status
    assert response.json()["error"]["code"] == code
    assert list(media_root.glob("ads/*/*")) == []


def test_set_main_then_delete_images(client, user, image_url, media_root):
    first, second, third = [upload(client, image_url, user).json() for _ in range(3)]
    assert [i["is_main"] for i in (first, second, third)] == [True, False, False]
    headers = user["headers"]

    response = client.patch(f"{image_url}/{third['id']}/main", headers=headers)
    assert response.status_code == 200, response.text
    assert response.json() == third | {"is_main": True}
    detail_url = image_url.removesuffix("/images")
    images = client.get(detail_url, headers=headers).json()["images"]
    assert [image["is_main"] for image in images] == [False, False, True]

    for deleted, remaining in ((second, [False, True]), (third, [True]), (first, [])):
        response = client.delete(f"{image_url}/{deleted['id']}", headers=headers)
        assert response.status_code == 204
        assert response.content == b""
        assert client.get(deleted["image_url"]).status_code == 404
        assert len(list(media_root.glob("ads/*/*"))) == len(remaining)
        images = client.get(detail_url, headers=headers).json()["images"]
        assert [image["is_main"] for image in images] == remaining
    assert client.get("/api/v1/ads", headers=headers).json()["items"][0]["main_image_url"] is None


@pytest.mark.parametrize(
    ("kind", "status", "code"),
    [
        ("unauthenticated", 401, "UNAUTHORIZED"),
        ("foreign_ad", 403, "NOT_AD_OWNER"),
        ("missing_ad", 404, "AD_NOT_FOUND"),
        ("archived", 409, "AD_NOT_EDITABLE"),
        ("hidden", 409, "AD_NOT_EDITABLE"),
    ],
)
def test_image_permissions(client, user, other_user, image_url, kind, status, code):
    image_id = upload(client, image_url, user).json()["id"]
    headers = user["headers"]
    if kind == "unauthenticated":
        headers = {}
    elif kind == "foreign_ad":
        headers = other_user["headers"]
    elif kind == "missing_ad":
        image_url = "/api/v1/ads/99999/images"
    else:
        with SessionLocal.begin() as db:
            db.get(Advertisement, int(image_url.split("/")[-2])).status = kind

    responses = (
        client.post(image_url, headers=headers, files={"file": image_file()}),
        client.patch(f"{image_url}/{image_id}/main", headers=headers),
        client.delete(f"{image_url}/{image_id}", headers=headers),
    )
    for response in responses:
        assert response.status_code == status
        assert response.json()["error"]["code"] == code


def test_foreign_image_id_is_not_found(client, user, image_url):
    ad = create_ad(client, user["headers"])
    other_url = f"/api/v1/ads/{ad['id']}/images"
    image_id = upload(client, other_url, user).json()["id"]
    path = f"{image_url}/{image_id}"
    for response in (
        client.patch(f"{path}/main", headers=user["headers"]),
        client.delete(path, headers=user["headers"]),
    ):
        assert response.status_code == 404
        assert response.json()["error"]["code"] == "IMAGE_NOT_FOUND"


def test_images_can_be_changed_on_closed_ad(client, user, image_url):
    headers = user["headers"]
    ad_url = image_url.removesuffix("/images")
    assert client.post(f"{ad_url}/close", headers=headers).status_code == 200
    image = upload(client, image_url, user)
    assert image.status_code == 201
    image_path = f"{image_url}/{image.json()['id']}"
    assert client.patch(f"{image_path}/main", headers=headers).status_code == 200
    assert client.delete(image_path, headers=headers).status_code == 204


def test_external_image_urls_keep_working(client, user, image_url):
    ad_id = int(image_url.split("/")[-2])
    external_url = "https://example.org/legacy.png"
    with SessionLocal.begin() as db:
        db.add(AdImage(ad_id=ad_id, image_url=external_url, is_main=True))
    headers = user["headers"]
    detail = client.get(image_url.removesuffix("/images"), headers=headers).json()
    assert detail["images"][0]["image_url"] == external_url
    assert client.get("/api/v1/ads", headers=headers).json()["items"][0]["main_image_url"] == external_url


def test_image_routes_in_openapi(client):
    paths = client.get("/openapi.json").json()["paths"]
    root = "/api/v1/ads/{ad_id}/images"
    assert "201" in paths[root]["post"]["responses"]
    assert "204" in paths[root + "/{image_id}"]["delete"]["responses"]
    assert "200" in paths[root + "/{image_id}/main"]["patch"]["responses"]


@pytest.mark.parametrize("operation", ["upload", "delete"])
def test_photo_file_consistent_after_database_rollback(client, user, image_url, media_root, operation):
    photo = upload(client, image_url, user).json() if operation == "delete" else None

    def fail_before_commit(session):
        session.flush()
        raise RuntimeError("test transaction rollback")

    event.listen(SessionLocal, "before_commit", fail_before_commit)
    try:
        with pytest.raises(RuntimeError, match="test transaction rollback"):
            if photo is None:
                upload(client, image_url, user)
            else:
                client.delete(f"{image_url}/{photo['id']}", headers=user["headers"])
    finally:
        event.remove(SessionLocal, "before_commit", fail_before_commit)

    with SessionLocal() as db:
        images = list(db.scalars(select(AdImage)))
    files = list(media_root.glob("ads/*/*"))
    if photo is None:
        assert images == []
        assert files == []
    else:
        assert [image.id for image in images] == [photo["id"]]
        assert [file.name for file in files] == [photo["image_url"].rsplit("/", 1)[1]]
        assert client.get(photo["image_url"]).status_code == 200
