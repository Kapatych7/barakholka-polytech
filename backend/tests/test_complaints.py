from concurrent.futures import ThreadPoolExecutor

import pytest
from sqlalchemy import select

from app.db.session import SessionLocal
from app.models import Advertisement, Complaint
from tests.conftest import create_ad


@pytest.fixture
def complaint_url(client, user):
    ad = create_ad(client, user["headers"])
    return f"/api/v1/ads/{ad['id']}/complaints"


@pytest.mark.parametrize(
    ("reason", "body", "expected_comment"),
    [
        ("spam", {}, None),
        ("fraud", {"comment": "Просит предоплату."}, "Просит предоплату."),
        ("prohibited_item", {"comment": " \t "}, None),
        ("wrong_category", {"comment": ""}, None),
        ("other", {"comment": None}, None),
    ],
)
def test_submit_complaint(client, other_user, complaint_url, reason, body, expected_comment):
    ad_url = complaint_url.removesuffix("/complaints")
    ad_id = int(ad_url.rsplit("/", 1)[1])
    headers = other_user["headers"]
    response = client.post(complaint_url, json={"reason": reason, **body}, headers=headers)
    assert response.status_code == 201, response.text
    data = response.json()
    assert data == {
        "id": data["id"],
        "reporter_id": other_user["user"]["id"],
        "ad_id": ad_id,
        "reason": reason,
        "comment": expected_comment,
        "status": "new",
        "created_at": data["created_at"],
    }
    assert data["created_at"].endswith("Z")
    assert client.get(ad_url, headers=headers).json()["status"] == "active"
    with SessionLocal() as db:
        assert db.get(Complaint, data["id"]).moderator_id is None


def test_cannot_report_own_ad(client, user, complaint_url):
    response = client.post(complaint_url, json={"reason": "spam"}, headers=user["headers"])
    assert response.status_code == 403
    assert response.json()["error"]["code"] == "CANNOT_REPORT_SELF"


def test_duplicate_complaint(client, other_user, complaint_url):
    def post():
        return client.post(complaint_url, json={"reason": "spam"}, headers=other_user["headers"])

    with ThreadPoolExecutor(max_workers=2) as pool:
        responses = [pool.submit(post), pool.submit(post)]
        created, duplicate = sorted((future.result() for future in responses), key=lambda r: r.status_code)
    assert created.status_code == 201
    assert duplicate.status_code == 409
    assert duplicate.json()["error"]["code"] == "DUPLICATE_COMPLAINT"
    with SessionLocal() as db:
        assert len(db.scalars(select(Complaint)).all()) == 1


@pytest.mark.parametrize("status", ["closed", "archived", "hidden", "missing"])
def test_ad_unavailable_for_reporter(client, other_user, complaint_url, status):
    ad_id = int(complaint_url.split("/")[-2])
    if status == "missing":
        complaint_url = "/api/v1/ads/99999/complaints"
    else:
        with SessionLocal.begin() as db:
            db.get(Advertisement, ad_id).status = status
    response = client.post(complaint_url, json={"reason": "spam"}, headers=other_user["headers"])
    assert response.status_code == 404
    assert response.json()["error"]["code"] == "AD_NOT_FOUND"


@pytest.mark.parametrize(
    ("body", "code"),
    [
        ({"reason": "unknown"}, "INVALID_REASON"),
        ({"reason": 1}, "VALIDATION_ERROR"),
        ({}, "VALIDATION_ERROR"),
        ({"reason": "spam", "status": "accepted"}, "VALIDATION_ERROR"),
        ({"reason": "spam", "reporter_id": 1}, "VALIDATION_ERROR"),
        ({"reason": "spam", "comment": "bad\x00text"}, "VALIDATION_ERROR"),
    ],
)
def test_rejects_invalid_complaint(client, other_user, complaint_url, body, code):
    response = client.post(complaint_url, json=body, headers=other_user["headers"])
    assert response.status_code == 422
    assert response.json()["error"]["code"] == code


def test_complaint_requires_auth(client, complaint_url):
    response = client.post(complaint_url, json={"reason": "spam"})
    assert response.status_code == 401
    assert response.json()["error"]["code"] == "UNAUTHORIZED"


def test_complaint_in_openapi(client):
    spec = client.get("/openapi.json").json()
    assert "201" in spec["paths"]["/api/v1/ads/{ad_id}/complaints"]["post"]["responses"]
