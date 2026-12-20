# Архитектура и хранение данных

[Запуск](../README.md) · [API](api.md) · [Результаты проверок](testing.md)

## Гексагональная архитектура

Сервис работает в одном Java-процессе. [Bridge360Server](../src/main/java/bridge360/Bridge360Server.java)
связывает HTTP-сервер JDK, сценарии найма, алгоритм подбора и файловую H2.
Четыре потока обслуживают запросы на локальном интерфейсе.

Стрелки показывают зависимости кода. Ядро определяет, какие операции нужны ему от хранилища.
Адаптер JDBC реализует эти интерфейсы, поэтому бизнес-правила можно проверить с данными в памяти.

```mermaid
flowchart LR
    HTTP["adapter.http · HTTP и Jackson"] --> UseCases
    subgraph Core["Ядро"]
        UseCases["application · сценарии"] --> Domain["domain · правила"]
        UseCases --> Ports["application.port · интерфейсы хранения"]
        Ports --> Domain
    end
    JDBC["adapter.jdbc · SQL и H2"] --> Ports
```

- **Домен.** [Actor](../src/main/java/bridge360/domain/Actor.java) требует положительный ID компании для её
  представителя.
  У рекрутера ID компании отсутствует. [HiringAction](../src/main/java/bridge360/domain/HiringAction.java) задаёт
  роли и переходы. [Подбор](../src/main/java/bridge360/domain/matching/RuleBasedCandidateMatcher.java)
  сравнивает три критерия и сортирует кандидатов по убыванию баллов, затем по возрастанию ID.
- **Вход в приложение.** [HiringApplication](../src/main/java/bridge360/application/HiringApplication.java)
  проверяет существование компании и передаёт сценариям одного участника на время транзакции.
  Публичные методы сервисов отвечают за вакансии, кандидатов, подбор, найм, релокацию и аналитику.
- **Выходные порты.** [Интерфейсы](../src/main/java/bridge360/application/port) описывают транзакцию
  и пять репозиториев. Для аналитики используются готовые строки и счётчики. Только HTTP-адаптер собирает CSV.

[Задача Gradle checkCore](../build.gradle) при каждой сборке отдельно компилирует оба пакета ядра
с пустым путём к библиотекам и модулем `java.base`. Импорт JDBC, Jackson или HTTP-адаптера сломает сборку.

## Путь запроса на подтверждение офера

1. [Router](../src/main/java/bridge360/adapter/http/Router.java) выбирает маршрут и читает заголовки через
   [ActorResolver](../src/main/java/bridge360/adapter/http/ActorResolver.java).
   [HiringController](../src/main/java/bridge360/adapter/http/HiringController.java) связывает запрос
   `POST /applications/{id}/confirm-offer` с действием `CONFIRM_OFFER`.
2. [HiringService](../src/main/java/bridge360/application/HiringService.java) проверяет роль, находит ID вакансии
   и через [VacancyService](../src/main/java/bridge360/application/VacancyService.java) блокирует её строку
   командой `SELECT … FOR UPDATE`. Сервис проверяет владельца и открытость вакансии.
   После получения блокировки он заново читает статус кандидатуры. Предложение и закрытие используют ту же блокировку.
3. Только из `accepted` сервис меняет статус, добавляет событие в историю и создаёт четыре пункта
   [релокации](../src/main/java/bridge360/application/RelocationService.java) по **ID кандидатуры**.
   Все репозитории используют одно соединение из пула H2.
4. HTTP-адаптер готовит ответ внутри вызова. [Database](../src/main/java/bridge360/adapter/jdbc/Database.java)
   фиксирует транзакцию после сериализации. Ошибка вставки или подготовки ответа приводит к откату.
   Передача байтов в сеть происходит после фиксации. При обрыве связи результат можно проверить через историю.

## Связи в БД

```mermaid
erDiagram
    companies ||--o{ vacancies : owns
    vacancies ||--o{ applications : receives
    candidates ||--o{ applications : proposed
    applications ||--|{ application_history : records
    applications ||--o{ relocation_items : requires
```

[Схема H2](../src/main/resources/db/schema.sql) запускается до первой прикладной транзакции. При старте добавляются
только недостающие компании: ID 1 («Альфа») и ID 2 («Бета»). Повторный запуск сохраняет данные. Для старых баз
[Database](../src/main/java/bridge360/adapter/jdbc/Database.java) проверяет типы столбцов бюджета и ожиданий и меняет
DECIMAL(19,2) на DECFLOAT(1000). Существующие значения сохраняются. Если процесс остановится между двумя операциями
DDL, при следующем запуске сервис обновит оставшийся столбец. Новые базы сразу используют нужный тип.

- Вакансия содержит условия и ID владельца. Кандидат хранит специализацию, стаж и зарплатные ожидания.
- Кандидатура связывает вакансии с кандидатами. Ограничение уникальности на `(vacancy_id, candidate_id)` исключает
  повтор пары даже после отказа.
- История хранится отдельно от статуса. Для первого события предыдущий статус равен NULL. При отказе обязательна
  причина. События упорядочены по ID, время записано с часовым поясом.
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

У вакансии собственные состояния `open` и `closed`. Рекрутер закрывает её вручную после первого выхода. Другие
кандидатуры сохраняют свои статусы. Отметки в уже созданном чек-листе не меняют статус найма и остаются доступны. В
учебной модели оформление визы и других пунктов не служит юридическим условием выхода.
