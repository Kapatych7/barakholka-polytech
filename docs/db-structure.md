> Актуальная структура БД (с учётом правок по задаче #2: миграции `0001` и `0002`).

# Описание структур таблиц (MVP «Барахолка Политех»)

Данный документ содержит описание структуры базы данных для мобильного приложения «Барахолка Политех». Структура спроектирована с учётом требований MVP (размещение объявлений, места встречи, обмен сообщениями, жалобы и модерация).

## 1\. Таблица Users (Пользователи)

Хранит данные студентов, модераторов и администраторов. В рамках MVP регистрация реализована по email и паролю (интеграция с Личным кабинетом Политеха перенесена в план-максимум).

| Поле | Тип данных | Ограничения (Констрейнты) | Описание |
|---|---|---|---|
| id | INT | PK, NOT NULL, AUTO_INCREMENT | Уникальный внутренний идентификатор пользователя. |
| email | VARCHAR(255) | NOT NULL, UNIQUE | Почта пользователя. |
| password_hash | VARCHAR(255) | NOT NULL | Хэш пароля. |
| first_name | VARCHAR(100) | NOT NULL | Имя. |
| last_name | VARCHAR(100) | NOT NULL | Фамилия. |
| role | VARCHAR(20) | NOT NULL, DEFAULT 'user', CHECK (role IN ('user', 'moderator', 'admin')) | Роль пользователя в системе. |
| created_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP | Дата и время регистрации (UTC). |
| is_active | BOOLEAN | NOT NULL, DEFAULT TRUE | Флаг активности аккаунта. FALSE — пользователь заблокирован/удалил аккаунт, но данные сохранены. |

## 2\. Таблица Categories (Категории)

Справочник категорий (Учебники, Техника, Одежда, Услуги, Другое) для фильтрации объявлений.

| Поле | Тип данных | Ограничения (Констрейнты) | Описание |
|---|---|---|---|
| id | INT | PK, NOT NULL, AUTO_INCREMENT | Уникальный идентификатор категории. |
| name | VARCHAR(100) | NOT NULL, UNIQUE | Название категории. |

## 3\. Таблица Locations (Места встречи)

Справочник общежитий и учебных корпусов Московского Политеха (начальное наполнение: 11 общежитий и 5 учебных корпусов).

| Поле | Тип данных | Ограничения (Констрейнты) | Описание |
|---|---|---|---|
| id | INT | PK, NOT NULL, AUTO_INCREMENT | Уникальный идентификатор места встречи. |
| name | VARCHAR(100) | NOT NULL, UNIQUE | Название общежития или учебного корпуса. |
| location_type | VARCHAR(20) | NOT NULL, CHECK (location_type IN ('dormitory', 'academic_building')) | Тип площадки. |
| address | VARCHAR(255) | NOT NULL | Адрес площадки. |

## 4\. Таблица Advertisements (Объявления)

Основная сущность для хранения информации о товарах.

| Поле | Тип данных | Ограничения (Констрейнты) | Описание |
|---|---|---|---|
| id | INT | PK, NOT NULL, AUTO_INCREMENT | Уникальный идентификатор объявления. |
| user_id | INT | FK (Users.id), ON DELETE RESTRICT, NOT NULL | Автор объявления. |
| category_id | INT | FK (Categories.id), ON DELETE RESTRICT, NOT NULL | Категория товара. |
| location_id | INT | FK (Locations.id), ON DELETE RESTRICT, NOT NULL | Место встречи (общежитие или корпус). |
| title | VARCHAR(255) | NOT NULL | Заголовок объявления. |
| description | TEXT | NOT NULL | Подробное описание. |
| price | DECIMAL(10, 2) | NOT NULL, CHECK (price >= 0) | Стоимость товара (если 0, отдают даром). |
| status | VARCHAR(50) | NOT NULL, DEFAULT 'active', CHECK (status IN ('active', 'closed', 'archived', 'hidden')) | Статус активности (`hidden` — скрыто модератором). |
| created_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP | Дата создания (UTC). |
| updated_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP | Дата последнего обновления (UTC). |

### Реализация `updated_at` в PostgreSQL

```sql
CREATE OR REPLACE FUNCTION set_updated_at()
RETURNS TRIGGER AS $$
BEGIN NEW.updated_at = NOW(); RETURN NEW; END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_ads_updated_at
BEFORE UPDATE ON advertisements
FOR EACH ROW EXECUTE FUNCTION set_updated_at();
```

## 5\. Таблица Ad_Images (Фотографии объявлений)

Вынесена в отдельную таблицу, так как у одного объявления может быть несколько фото (связь 1:N).

| Поле | Тип данных | Ограничения (Констрейнты) | Описание |
|---|---|---|---|
| id | INT | PK, NOT NULL, AUTO_INCREMENT | Уникальный идентификатор фото. |
| ad_id | INT | FK (Advertisements.id) ON DELETE CASCADE, NOT NULL | К какому объявлению относится. |
| image_url | VARCHAR(500) | NOT NULL | Ссылка на файл изображения на сервере. |
| is_main | BOOLEAN | NOT NULL, DEFAULT FALSE | Флаг, является ли фото главным. |

## 6\. Таблица Chats (Чаты)

Создаёт «комнату» для общения между покупателем и продавцом по конкретному объявлению.

| Поле | Тип данных | Ограничения (Констрейнты) | Описание |
|---|---|---|---|
| id | INT | PK, NOT NULL, AUTO_INCREMENT | Уникальный идентификатор чата. |
| ad_id | INT | FK (Advertisements.id) ON DELETE CASCADE, NOT NULL | Объявление, по которому идёт обсуждение. |
| buyer_id | INT | FK (Users.id), ON DELETE RESTRICT, NOT NULL | Пользователь, который откликнулся. |
| created_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP | Дата начала переписки (UTC). |

*Системное ограничение: `UNIQUE(ad_id, buyer_id)` — чтобы один и тот же покупатель не мог создать два разных чата по одному объявлению.*

*Системное ограничение: `buyer_id != user_id` продавца — пользователь не может создать чат с самим собой, проверяется на уровне backend-логики при создании чата.*

## 7\. Таблица Messages (Сообщения в чате)

Хранит сами сообщения внутри чатов.

| Поле | Тип данных | Ограничения (Констрейнты) | Описание |
|---|---|---|---|
| id | INT | PK, NOT NULL, AUTO_INCREMENT | Уникальный идентификатор сообщения. |
| chat_id | INT | FK (Chats.id) ON DELETE CASCADE, NOT NULL | Ссылка на чат. |
| sender_id | INT | FK (Users.id), ON DELETE RESTRICT, NOT NULL | Отправитель сообщения (покупатель/продавец). |
| text | TEXT | NOT NULL | Текст сообщения. |
| is_read | BOOLEAN | NOT NULL, DEFAULT FALSE | Признак прочтения сообщения получателем. |
| created_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP | Дата и время отправки (UTC). |

## 8\. Таблица Complaints (Жалобы)

Хранит жалобы пользователей на объявления и их статус обработки модератором.

| Поле | Тип данных | Ограничения (Констрейнты) | Описание |
|---|---|---|---|
| id | INT | PK, NOT NULL, AUTO_INCREMENT | Уникальный идентификатор жалобы. |
| reporter_id | INT | FK (Users.id), ON DELETE RESTRICT, NOT NULL | Пользователь, подавший жалобу. |
| ad_id | INT | FK (Advertisements.id), ON DELETE RESTRICT, NOT NULL | Объявление, на которое подана жалоба. |
| moderator_id | INT | FK (Users.id), ON DELETE RESTRICT, NULL | Модератор, взявший жалобу в работу. |
| reason | VARCHAR(32) | NOT NULL, CHECK (reason IN ('spam', 'fraud', 'prohibited_item', 'wrong_category', 'other')) | Причина жалобы. |
| comment | TEXT | NULL | Дополнительный комментарий пользователя. |
| status | VARCHAR(20) | NOT NULL, DEFAULT 'new', CHECK (status IN ('new', 'in_review', 'accepted', 'rejected')) | Статус обработки жалобы. |
| created_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP | Дата создания жалобы (UTC). |
| updated_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP | Дата последнего обновления (UTC, триггер `trg_complaints_updated_at`). |

*Системные ограничения:*
- `UNIQUE(reporter_id, ad_id)` — один пользователь не может подать две жалобы на одно объявление.
- `CHECK ((status = 'new' AND moderator_id IS NULL) OR (status IN ('in_review', 'accepted', 'rejected') AND moderator_id IS NOT NULL))` — согласованность статуса и назначенного модератора.

## 9\. Правила удаления (Soft Delete) и переходы статусов

В рабочей версии приложения объявления не удаляются физически из БД (чтобы не сломать историю чатов и жалоб). Вместо этого меняется их статус:
- Автор: `active → closed`, `closed → active`, `active/closed → archived`.
- Модератор: может скрыть объявление (`hidden`).
- Физическое удаление (`DELETE`) используется только на этапе разработки/тестирования.

## 10\. Индексы для поиска (План-максимум, при работе над MVP не использовать)

Для ускорения фильтрации и поиска при увеличении количества объявлений необходимо прописать индексы для полей: `advertisements.category_id`, `advertisements.location_id`, `advertisements.status`, `advertisements.created_at`, `advertisements.price`, `advertisements.title + advertisements.description`, а также FK-индексы (`ad_images.ad_id`, `messages.chat_id`, `complaints.ad_id`).
