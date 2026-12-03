from concurrent.futures import ThreadPoolExecutor
from datetime import datetime

import pytest

from app.db.session import SessionLocal
from app.models import Advertisement, Chat, Message
from tests.conftest import create_ad, register

CHATS = "/api/v1/chats"


@pytest.fixture
def ad_chats_url(client, user):
    ad = create_ad(client, user["headers"])
    return f"/api/v1/ads/{ad['id']}/chats"


@pytest.fixture
def chat_url(client, other_user, ad_chats_url):
    response = client.post(ad_chats_url, headers=other_user["headers"])
    assert response.status_code == 201, response.text
    return f"{CHATS}/{response.json()['id']}"


def send(client, chat_url, participant, text):
    response = client.post(f"{chat_url}/messages", json={"text": text}, headers=participant["headers"])
    assert response.status_code == 201, response.text
    message = response.json()
    assert message["sender_id"] == participant["user"]["id"]
    assert message["text"] == text
    assert message["is_read"] is False
    return message


def set_ad_status(ad_chats_url, status):
    with SessionLocal.begin() as db:
        db.get(Advertisement, int(ad_chats_url.split("/")[-2])).status = status


def test_create_and_reopen_chat(client, user, other_user, ad_chats_url):
    def open_chat():
        return client.post(ad_chats_url, headers=other_user["headers"])

    with ThreadPoolExecutor(max_workers=2) as pool:
        requests = [pool.submit(open_chat), pool.submit(open_chat)]
        existing, created = sorted((request.result() for request in requests), key=lambda r: r.status_code)
    assert (existing.status_code, created.status_code) == (200, 201)
    chat = created.json()
    assert chat == existing.json()
    assert chat == {
        "id": chat["id"],
        "ad_id": int(ad_chats_url.split("/")[-2]),
        "buyer_id": other_user["user"]["id"],
        "seller_id": user["user"]["id"],
        "created_at": chat["created_at"],
    }
    assert chat["created_at"].endswith("Z")

    set_ad_status(ad_chats_url, "closed")
    assert open_chat().status_code == 200


@pytest.mark.parametrize(
    ("mode", "status", "code"),
    [
        ("self", 403, "CANNOT_CHAT_WITH_SELF"),
        ("missing", 404, "AD_NOT_FOUND"),
        ("closed", 409, "AD_NOT_ACTIVE"),
        ("archived", 409, "AD_NOT_ACTIVE"),
        ("hidden", 409, "AD_NOT_ACTIVE"),
    ],
)
def test_cannot_create_chat(client, user, other_user, ad_chats_url, mode, status, code):
    headers = other_user["headers"]
    if mode == "self":
        headers = user["headers"]
    elif mode == "missing":
        ad_chats_url = "/api/v1/ads/99999/chats"
    else:
        set_ad_status(ad_chats_url, mode)
    response = client.post(ad_chats_url, headers=headers)
    assert response.status_code == status
    assert response.json()["error"]["code"] == code


def test_chat_detail(client, user, other_user, chat_url):
    for participant in (user, other_user):
        response = client.get(chat_url, headers=participant["headers"])
        assert response.status_code == 200, response.text
        data = response.json()
        assert data["ad"]["price"] == "1200.00"
        assert data["ad"]["status"] == "active"
        for role, person in (("buyer", other_user), ("seller", user)):
            assert data[role] == {key: person["user"][key] for key in ("id", "first_name", "last_name")}


def test_chat_list_and_history_sort_before_pagination(client, user, other_user, chat_url):
    first = send(client, chat_url, user, "Есть в наличии")
    last = send(client, chat_url, other_user, "Где забрать?")
    ad = create_ad(client, user["headers"], title="Пустой чат")
    empty = client.post(f"/api/v1/ads/{ad['id']}/chats", headers=other_user["headers"]).json()
    third = register(client)
    third_headers = {"Authorization": f"Bearer {third['access_token']}"}
    client.post(f"/api/v1/ads/{ad['id']}/chats", headers=third_headers)
    with SessionLocal.begin() as db:
        db.get(Chat, empty["id"]).created_at = datetime(2020, 1, 1)
        db.get(Message, first["id"]).created_at = datetime(2020, 1, 2)
        db.get(Message, last["id"]).created_at = datetime(2020, 1, 2)

    buyer = other_user["headers"]
    response = client.get(CHATS, params={"limit": 1}, headers=buyer)
    assert response.status_code == 200, response.text
    page = response.json()
    assert page["pagination"] == {"limit": 1, "offset": 0, "total": 2}
    item = page["items"][0]
    assert item["id"] == first["chat_id"]
    assert item["ad_title"] == "Продам учебник по программированию"
    assert item["last_message"] == {"text": last["text"], "created_at": "2020-01-02T00:00:00Z"}
    assert item["interlocutor"] == {key: user["user"][key] for key in ("id", "first_name", "last_name")}
    assert item["unread_count"] == 1
    empty_item = client.get(CHATS, params={"offset": 1}, headers=buyer).json()["items"][0]
    assert empty_item["id"] == empty["id"]
    assert empty_item["last_message"] is None
    assert empty_item["unread_count"] == 0
    assert client.get(CHATS, params={"offset": 10}, headers=buyer).json()["items"] == []
    assert client.get(CHATS, headers=user["headers"]).json()["pagination"]["total"] == 3

    for participant in (user, other_user):
        history = client.get(f"{chat_url}/messages", params={"limit": 1}, headers=participant["headers"])
        assert history.status_code == 200, history.text
        assert history.json()["pagination"] == {"limit": 1, "offset": 0, "total": 2}
        assert history.json()["items"] == [last | {"created_at": "2020-01-02T00:00:00Z"}]
    history = client.get(f"{chat_url}/messages", params={"offset": 1}, headers=buyer).json()
    assert history["items"] == [first | {"created_at": "2020-01-02T00:00:00Z"}]
    assert client.get(chat_url, headers=buyer).status_code == 200
    assert client.get(CHATS, headers=buyer).json()["items"][0]["unread_count"] == 1


def test_read_marks_only_incoming_up_to_boundary_and_is_idempotent(client, user, other_user, chat_url):
    first = send(client, chat_url, user, "Первое")
    outgoing = send(client, chat_url, other_user, "Ответ")
    later = send(client, chat_url, user, "Следующее")
    with SessionLocal.begin() as db:
        for item in (first, outgoing, later):
            db.get(Message, item["id"]).created_at = datetime(2020, 1, 1)
    headers = other_user["headers"]

    def mark_read(message):
        response = client.patch(
            f"{chat_url}/read", json={"last_read_message_id": message["id"]}, headers=headers
        )
        assert response.status_code == 200, response.text
        return response.json()

    assert mark_read(outgoing) == {
        "chat_id": first["chat_id"],
        "last_read_message_id": outgoing["id"],
        "unread_count": 1,
    }
    assert mark_read(first)["unread_count"] == 1
    assert mark_read(outgoing)["unread_count"] == 1
    items = client.get(f"{chat_url}/messages", headers=user["headers"]).json()["items"]
    assert [(item["id"], item["is_read"]) for item in items] == [
        (later["id"], False),
        (outgoing["id"], False),
        (first["id"], True),
    ]
    assert mark_read(later)["unread_count"] == 0


def test_invalid_read_boundary(client, user, other_user, chat_url):
    ad = create_ad(client, user["headers"])
    another_chat_id = client.post(f"/api/v1/ads/{ad['id']}/chats", headers=other_user["headers"]).json()["id"]
    foreign = send(client, f"{CHATS}/{another_chat_id}", user, "В другом чате")

    for message_id, code in (
        (99999, "INVALID_MESSAGE_ID"),
        (foreign["id"], "INVALID_MESSAGE_ID"),
        (True, "VALIDATION_ERROR"),
        ("1", "VALIDATION_ERROR"),
        (1.5, "VALIDATION_ERROR"),
        (None, "VALIDATION_ERROR"),
    ):
        response = client.patch(
            f"{chat_url}/read", json={"last_read_message_id": message_id}, headers=other_user["headers"]
        )
        assert response.status_code == 422
        assert response.json()["error"]["code"] == code


def test_send_after_closing_and_archiving_but_not_when_hidden(
    client, user, other_user, chat_url, ad_chats_url
):
    for status in ("closed", "archived"):
        set_ad_status(ad_chats_url, status)
        message = send(client, chat_url, user, status)
    set_ad_status(ad_chats_url, "hidden")
    response = client.post(f"{chat_url}/messages", json={"text": "Скрыто"}, headers=user["headers"])
    assert response.status_code == 409
    assert response.json()["error"]["code"] == "CHAT_READ_ONLY"
    headers = other_user["headers"]
    history = client.get(f"{chat_url}/messages", headers=headers)
    assert history.status_code == 200
    assert history.json()["pagination"]["total"] == 2
    response = client.patch(f"{chat_url}/read", json={"last_read_message_id": message["id"]}, headers=headers)
    assert response.status_code == 200
    assert response.json()["unread_count"] == 0


@pytest.mark.parametrize("text", ["", " \t\n"])
def test_cannot_send_empty_message(client, user, chat_url, text):
    response = client.post(f"{chat_url}/messages", json={"text": text}, headers=user["headers"])
    assert response.status_code == 422
    assert response.json()["error"]["code"] == "EMPTY_MESSAGE"


def test_chat_permissions_and_missing_chat(client, user, chat_url, ad_chats_url):
    data = register(client)
    outsider = {"Authorization": f"Bearer {data['access_token']}"}
    operations = (
        ("GET", "", {}),
        ("GET", "/messages", {}),
        ("POST", "/messages", {"json": {"text": "Привет"}}),
        ("PATCH", "/read", {"json": {"last_read_message_id": 1}}),
    )
    for method, suffix, args in operations:
        unauthorized = client.request(method, f"{chat_url}{suffix}", **args)
        assert unauthorized.status_code == 401
        assert unauthorized.json()["error"]["code"] == "UNAUTHORIZED"
        forbidden = client.request(method, f"{chat_url}{suffix}", headers=outsider, **args)
        assert forbidden.status_code == 403
        assert forbidden.json()["error"]["code"] == "CHAT_ACCESS_DENIED"
        missing = client.request(method, f"{CHATS}/99999{suffix}", headers=user["headers"], **args)
        assert missing.status_code == 404
        assert missing.json()["error"]["code"] == "CHAT_NOT_FOUND"

    assert client.get(CHATS, headers=outsider).json()["items"] == []
    assert client.get(CHATS).status_code == 401
    assert client.post(ad_chats_url).status_code == 401
    for url in (CHATS, f"{chat_url}/messages"):
        response = client.get(url, params={"limit": 101, "offset": -1}, headers=user["headers"])
        assert response.status_code == 422
        assert response.json()["error"]["code"] == "VALIDATION_ERROR"


def test_chats_in_openapi(client):
    paths = client.get("/openapi.json").json()["paths"]
    assert {"200", "201"} <= paths["/api/v1/ads/{ad_id}/chats"]["post"]["responses"].keys()
    assert "get" in paths[CHATS]
    assert "get" in paths[f"{CHATS}/{{chat_id}}"]
    assert {"get", "post"} <= paths[f"{CHATS}/{{chat_id}}/messages"].keys()
    assert "patch" in paths[f"{CHATS}/{{chat_id}}/read"]
