# Архитектура и хранение данных

[Запуск](../README.md) · [API](api.md) · [Результаты проверок](testing.md)

Сервис работает в одном Java-процессе. Встроенный HTTP-сервер JDK принимает запросы на loopback-интерфейсе. Jackson преобразует JSON в типизированные записи Java. H2 хранит данные на диске. Внешние системы и комплексные серверные фреймворки не нужны.

```mermaid
flowchart LR
    Client[HTTP-клиент] --> Router[Router и ActorResolver]
    Router --> Handler[HiringApi]
    Handler --> Catalog[Карточки]
    Handler --> Applications[Найм]
    Handler --> Analytics[Аналитика]
    Catalog --> Matcher[Подбор]
    Applications --> Checklist[Чек-лист]
    Catalog --> DB[(H2)]
    Applications --> DB
    Checklist --> DB
    Analytics --> DB
```

[Router](../src/main/java/bridge360/http/Router.java) выбирает путь и метод. Для прикладных запросов он открывает транзакцию, определяет роль и проверяет существование компании. [HiringApi](../src/main/java/bridge360/hiring/HiringApi.java) разбирает тело и передаёт управление операциям найма. [Catalog](../src/main/java/bridge360/hiring/Catalog.java) проверяет поля, владельца и доступ к кандидатам. [Алгоритм подбора](../src/main/java/bridge360/matching/RuleBasedCandidateMatcher.java) работает с данными в памяти. [Analytics](../src/main/java/bridge360/hiring/Analytics.java) ограничивает выборку доступными вакансиями и считает текущие состояния.

[Application](../src/main/java/bridge360/Application.java) обслуживает HTTP-запросы в четырёх потоках. Встроенный пул H2 выдаёт соединение на время транзакции. При остановке приложение завершает обработку запросов и освобождает пул. [ActorResolver](../src/main/java/bridge360/http/ActorResolver.java) разбирает заголовки и проверяет компанию, [Actor](../src/main/java/bridge360/Actor.java) проверяет роль и принадлежность данных. Логика найма сообщает о нарушении правила через [BusinessException](../src/main/java/bridge360/BusinessException.java), а Router выбирает код HTTP.

## Связи в БД

```mermaid
erDiagram
    companies ||--o{ vacancies : owns
    vacancies ||--o{ applications : receives
    candidates ||--o{ applications : proposed
    applications ||--|{ application_history : records
    applications ||--o{ relocation_items : requires
```

[Схема H2](../src/main/resources/db/schema.sql) запускается до первой прикладной транзакции. При старте добавляются только недостающие компании. Повторный запуск сохраняет данные. Для старых баз [Database](../src/main/java/bridge360/db/Database.java) проверяет типы столбцов бюджета и ожиданий и меняет DECIMAL(19,2) на DECFLOAT(1000). Существующие значения сохраняются. Если процесс остановится между двумя операциями DDL, при следующем запуске сервис обновит оставшийся столбец. Новые базы сразу используют нужный тип.

- Вакансия содержит условия и ID владельца. Кандидат хранит специализацию, стаж и зарплатные ожидания.
- Кандидатура связывает вакансии с кандидатами. Ограничение уникальности на `(vacancy_id, candidate_id)` исключает повтор пары даже после отказа.
- История хранится отдельно от статуса. Для первого события предыдущий статус равен NULL. При отказе обязательна причина. События упорядочены по ID, время записано с часовым поясом.
- [Пункты релокации](../src/main/resources/db/relocation.sql) имеют составной ключ из ID кандидатуры и названия пункта.

## Правила изменения состояния

```mermaid
stateDiagram-v2
    [*] --> proposed : Рекрутер предлагает
    proposed --> rejected : Компания отказывает с причиной
    proposed --> accepted : Компания принимает
    accepted --> offer_confirmed : Компания подтверждает офер
    offer_confirmed --> started : Рекрутер отмечает выход
    rejected --> [*]
    started --> [*]
```

[Applications](../src/main/java/bridge360/hiring/Applications.java) блокирует общую строку вакансии через `SELECT … FOR UPDATE` до изменения состояния. Поэтому подтверждение, предложение и закрытие одной вакансии не обходят проверки друг друга. Для перехода сервис заново читает статус кандидатуры после получения блокировки.

Изменение статуса, история и вызов [JdbcChecklist](../src/main/java/bridge360/relocation/JdbcChecklist.java) получают одно JDBC-соединение. [Database](../src/main/java/bridge360/db/Database.java) делает commit после успешной сериализации ответа и rollback при исключении. При сбое создания любого пункта сохраняется предыдущее состояние, офер можно подтвердить повторно.

У вакансии собственные состояния `open` и `closed`. Рекрутер закрывает её вручную после первого выхода. Другие кандидатуры сохраняют свои статусы. Отметки в уже созданном чек-листе не меняют статус найма и остаются доступны. В учебной модели оформление визы и других пунктов не служит юридическим условием выхода.
