# Android-клиент «Барахолка Политех»

Приложение Kotlin + Android Views. Минимальная версия Android — 8.0 (API 26). Модуль `app` содержит экраны с ViewModel и навигацию.

## Сборка

Из этой папки с установленными JDK 17+ и Android SDK 36:

```sh
./gradlew :app:assembleDebug
```

Для эмулятора по умолчанию используется `http://10.0.2.2:8000/api/v1/`. Адрес можно передать параметром `-PapiBaseUrl=https://example.org/api/v1/`. Незашифрованное подключение разрешено в debug-сборке.

## Экраны MVP

```mermaid
flowchart TB
    Login[Вход] <--> Register[Регистрация]
    Login --> Feed[Лента]
    Register --> Feed
    Feed <--> Filters[Фильтры]
    Feed --> Ad[Карточка объявления]
    Feed <--> Chats[Чаты]
    Feed <--> Profile[Профиль]
    Feed <--> New[Новое объявление]
    Chats <--> Profile
    Chats <--> New
    Profile <--> New
    Profile --> MyAds[Мои объявления]
    MyAds --> Ad
    Ad --> Edit[Редактор своего объявления]
    New --> Ad
    Ad --> Thread[Переписка]
    Chats --> Thread
    Ad --> Complaint[Жалоба на объявление]
    Profile -->|Выход| Login
```

Основные вкладки — лента, создание объявления, чаты и профиль. Кнопка «Назад» на вложенном экране возвращает пользователя туда, откуда он пришёл.
