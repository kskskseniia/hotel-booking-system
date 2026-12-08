# Hotel Booking System

Учебная микросервисная система бронирования гостиничных номеров на Spring Boot и Spring Cloud. Проект демонстрирует регистрацию и JWT-аутентификацию пользователей, управление отелями и номерами, ручной и автоматический выбор номера, согласование бронирования между сервисами, компенсацию, идемпотентность и обработку конкурентных запросов.

## Стек

- Java 21
- Spring Boot 3.5.16
- Spring Cloud 2025.0.3
- Spring Cloud Gateway
- Netflix Eureka
- Spring Web MVC
- Spring Data JPA / Hibernate
- Spring Security / OAuth2 Resource Server / JWT
- Resilience4j CircuitBreaker
- H2 in-memory database
- Springdoc OpenAPI / Swagger UI
- JUnit 5, MockMvc, Spring Boot Test
- Maven Wrapper

## Архитектура

Проект состоит из четырёх самостоятельных Spring Boot приложений:

| Модуль | Назначение | Порт |
|---|---|---:|
| `eureka-server` | регистрация и динамическое обнаружение сервисов | 8761 |
| `api-gateway` | единая внешняя точка входа и маршрутизация запросов | 8080 |
| `hotel-service` | управление отелями, номерами, занятостью и временными блокировками | 8081 |
| `booking-service` | пользователи, JWT, создание и управление бронированиями | 8082 |

Booking Service и Hotel Service используют отдельные in-memory базы H2. Межсервисное взаимодействие выполняется через локальные транзакции без общей распределённой транзакции.

```mermaid
flowchart LR
    Client["Клиент / Swagger"] --> Gateway["API Gateway<br/>:8080"]
    Gateway -->|"Eureka discovery"| Booking["Booking Service<br/>:8082"]
    Gateway -->|"Eureka discovery"| Hotel["Hotel Service<br/>:8081"]
    Booking -->|"рекомендации, confirm, release"| Hotel

    Booking --- BookingDB[("Booking H2")]
    Hotel --- HotelDB[("Hotel H2")]
    Eureka["Eureka Server<br/>:8761"] -. "регистрация сервисов" .- Gateway
    Eureka -. "регистрация сервисов" .- Booking
    Eureka -. "регистрация сервисов" .- Hotel
```

### Создание бронирования

```mermaid
sequenceDiagram
    actor Client as Клиент
    participant Gateway as API Gateway
    participant Booking as Booking Service
    participant BookingDB as Booking H2
    participant Hotel as Hotel Service
    participant HotelDB as Hotel H2

    Client->>Gateway: POST /api/bookings
    Gateway->>Booking: POST /booking + JWT + X-Correlation-Id
    Booking->>BookingDB: создать PENDING по requestId
    opt autoSelect = true
        Booking->>Hotel: получить рекомендации
        Hotel-->>Booking: номера по timesBooked, затем id
    end
    Booking->>Hotel: confirm-availability
    Hotel->>HotelDB: блокировка, проверка дат, создание room_hold
    alt номер подтверждён
        Hotel-->>Booking: 204 No Content
        Booking->>BookingDB: PENDING → CONFIRMED
        Booking-->>Client: 201 Created
    else номер занят
        Hotel-->>Booking: 409 Conflict
        Booking->>BookingDB: следующий кандидат или CANCELLED
        Booking-->>Client: результат операции
    else временный сбой или timeout
        Booking->>Hotel: release / повторная компенсация
        Booking->>BookingDB: PENDING → CANCELLED
        Booking-->>Client: безопасная ошибка
    end
```

`requestId` защищает повторный клиентский запрос от создания дубликата. При временной ошибке незавершённую компенсацию повторяет фоновое восстановление. Вызовы Booking → Hotel защищены timeout, retry с backoff и Circuit Breaker: после четырёх операций и не менее 50% сбоев breaker временно прекращает HTTP-вызовы на 30 секунд.

## Модель данных

Booking Service и Hotel Service не используют общую базу. Идентификаторы `roomId` и `bookingId` связывают процессы логически, без внешнего ключа между сервисами.

### Booking Service

```mermaid
erDiagram
    USERS ||--o{ BOOKINGS : creates

    USERS {
        bigint id PK
        varchar username UK
        varchar password
        varchar role
        boolean deletion_requested
    }

    BOOKINGS {
        bigint id PK
        bigint user_id FK
        varchar request_id
        boolean request_auto_select
        bigint request_room_id
        varchar request_status
        bigint room_id
        date start_date
        date end_date
        varchar status
        timestamp created_at
        int cancellation_requests
    }
```

- `username` уникален.
- Пара `(user_id, request_id)` уникальна и обеспечивает входную идемпотентность.
- `status` хранит бизнес-состояние `PENDING`, `CONFIRMED` или `CANCELLED`.
- `request_status` позволяет отличать обработку запроса, успех и восстанавливаемую ошибку.

### Hotel Service

```mermaid
erDiagram
    HOTELS ||--o{ ROOMS : contains
    ROOMS ||--o{ ROOM_HOLDS : has

    HOTELS {
        bigint id PK
        text name
        text address
    }

    ROOMS {
        bigint id PK
        bigint hotel_id FK
        text number
        boolean available
        bigint times_booked
    }

    ROOM_HOLDS {
        bigint id PK
        bigint room_id FK
        bigint booking_id UK
        date start_date
        date end_date
    }
```

- `available` отражает эксплуатационную доступность номера, например ремонт.
- Занятость на даты определяется по пересечениям в `room_holds`.
- `booking_id` в `room_holds` уникален, поэтому повторное подтверждение не создаёт второе удержание.
- `times_booked` используется для сортировки рекомендаций и уменьшается при освобождении номера.

## Запуск в PowerShell

Требования: JDK 21 и PowerShell. Устанавливать Maven отдельно не требуется — в проекте находится Maven Wrapper.

Перед первым запуском создайте локальный файл окружения из безопасного шаблона:

```powershell
Copy-Item .env.example .env.local
```

Откройте `.env.local` и замените placeholders:

- `JAVA_HOME` — путь к JDK 21;
- `JWT_SECRET` — случайный секрет длиной не менее 32 байт;
- `ADMIN_BOOTSTRAP_ENABLED` — включение начального администратора;
- `ADMIN_USERNAME` и `ADMIN_PASSWORD` — данные начального администратора.

`.env.local` исключён из Git и не должен попадать в коммиты.

Каждый сервис запускается в отдельном терминале PowerShell из корня проекта:

```powershell
.\run-service.ps1 eureka-server
```

```powershell
.\run-service.ps1 hotel-service -Demo
```

```powershell
.\run-service.ps1 booking-service -Demo
```

```powershell
.\run-service.ps1 api-gateway
```

Ключ `-Demo` включает профиль `demo` в двух бизнес-сервисах. Он создаёт локальные тестовые аккаунты, отели и номера для демонстрации сценариев бронирования. Без этого профиля начальные demo-данные не создаются.

После запуска доступны:

- Eureka Server: http://localhost:8761
- API Gateway: http://localhost:8080
- Hotel Service: http://localhost:8081
- Booking Service: http://localhost:8082

## Демонстрационные данные

### Учётные записи

| Роль | Логин | Пароль |
|---|---|---|
| USER | `demo-user` | `DemoUser123!` |
| ADMIN | `demo-admin` | `DemoAdmin123!` |

Эти аккаунты создаются только профилем `demo`. В базе их пароли хранятся как BCrypt-хеши.

### Отели и номера

| Отель | Номер | Доступен | Число бронирований |
|---|---:|---:|---:|
| Москва | 101 | да | 0 |
| Москва | 102 | да | 2 |
| Москва | 103 | нет | 0 |
| Санкт-Петербург | 101 | да | 1 |
| Санкт-Петербург | 102 | да | 3 |

Номера комнат могут повторяться в разных отелях. Этот набор позволяет показать фильтрацию эксплуатационно недоступных номеров и автоматический выбор по возрастанию `timesBooked`, затем id.

## REST API

Внешние запросы проходят через API Gateway `http://localhost:8080`.

### Booking Service

| Метод | Внешний путь | Роль | Описание |
|---|---|---|---|
| POST | `/api/bookings/user/register` | Public | зарегистрировать USER и получить JWT |
| POST | `/api/bookings/user/auth` | Public | войти и получить JWT |
| POST | `/api/bookings/user` | ADMIN | создать USER или ADMIN |
| PATCH | `/api/bookings/user` | ADMIN | изменить роль пользователя |
| DELETE | `/api/bookings/user` | ADMIN | удалить пользователя и связанные бронирования |
| POST | `/api/bookings` | USER | создать бронирование вручную или с автоподбором |
| GET | `/api/bookings?page=0&size=20` | USER | получить страницу собственной истории бронирований |
| GET | `/api/bookings/{id}` | USER | получить собственное бронирование |
| DELETE | `/api/bookings/{id}` | USER | отменить собственное бронирование |
| GET | `/api/bookings/rooms/{roomId}` | ADMIN | получить историю бронирований номера |

История бронирований пользователя разбита на страницы. `page` начинается с `0` и по умолчанию равен `0`; `size` по умолчанию равен `20`, допустимый диапазон — от `1` до `100`. Ответ содержит `content`, `page`, `size`, `totalElements`, `totalPages`, `first` и `last`. Бронирования упорядочены по `createdAt DESC`, затем `id DESC`, поэтому порядок между страницами детерминирован.

### Hotel Service

| Метод | Внешний путь | Роль | Описание |
|---|---|---|---|
| POST | `/api/hotels` | ADMIN | создать отель |
| GET | `/api/hotels?page=0&size=20` | USER, ADMIN | получить страницу отелей |
| GET | `/api/hotels/statistics` | ADMIN | получить агрегаты загрузки по отелям с фильтрами и сортировкой |
| PUT | `/api/hotels/{id}` | ADMIN | обновить отель |
| DELETE | `/api/hotels/{id}` | ADMIN | удалить отель без номеров |
| POST | `/api/rooms` | ADMIN | добавить номер в отель |
| GET | `/api/rooms?page=0&size=20` | USER, ADMIN | получить страницу эксплуатационно доступных номеров |
| GET | `/api/rooms/statistics` | ADMIN | получить агрегаты загрузки и отфильтрованный список номеров |
| GET | `/api/rooms/recommend` | USER, ADMIN | получить номера по `timesBooked`, затем id |
| PUT | `/api/rooms/{id}` | ADMIN | обновить отель, обозначение и доступность номера |
| DELETE | `/api/rooms/{id}` | ADMIN | удалить номер без активного удержания |

Списки отелей и эксплуатационно доступных номеров разбиты на страницы. `page` начинается с `0` и по умолчанию равен `0`; `size` по умолчанию равен `20`, допустимый диапазон — от `1` до `100`. Ответ содержит `content`, `page`, `size`, `totalElements`, `totalPages`, `first` и `last`. Записи упорядочены по `id ASC`.

Статистика номеров поддерживает фильтры `hotelId` и `available`, а также сортировку по `timesBooked` через `sort=asc|desc`. Статистика отелей поддерживает поиск по подстроке `name` и `address` без учёта регистра и сортировку по суммарному `timesBooked` через `sort=asc|desc`. Для каждого отеля возвращаются количество доступных и недоступных номеров, суммарный и средний `timesBooked`. По умолчанию оба endpoint показывают наиболее загруженные записи первыми (`sort=desc`).

Если в статистике номеров передан несуществующий `hotelId`, API возвращает `404 Not Found` с указанием отсутствующего идентификатора.

Эти показатели не являются календарной статистикой занятости по датам: `available` означает эксплуатационную доступность номера, а `timesBooked` — текущий проектный счётчик подтверждённой загрузки, который уменьшается при освобождении номера, а не историческое количество всех бронирований.

Внутренние операции Hotel Service не публикуются через Gateway:

| Метод | Внутренний путь | Роль | Описание |
|---|---|---|---|
| POST | `/api/rooms/{id}/confirm-availability` | SERVICE | проверить даты и создать удержание |
| POST | `/api/rooms/{id}/release` | SERVICE | снять удержание при отмене или компенсации |

## Ключевые бизнес-правила

- USER видит, получает и отменяет только собственные бронирования.
- ADMIN управляет пользователями, отелями и номерами, просматривает историю номера и агрегированную статистику загрузки.
- `autoSelect=true` игнорирует переданный `roomId` и перебирает рекомендации по возрастанию `timesBooked`, затем id.
- Повторный запрос с тем же `requestId` и теми же данными возвращает прежний результат без второй брони.
- Тот же `requestId` с другим содержимым возвращает `409 Conflict`.
- Пересекающиеся даты одного номера защищены блокировкой и проверкой `room_holds`.
- Удаление отеля с номерами и номера с активным удержанием возвращает `409 Conflict`.
- Отмена сохраняет бронь в истории со статусом `CANCELLED` и освобождает номер.
- Межсервисные транспортные и `5xx` ошибки повторяются ограниченное число раз с увеличением интервала; доменные `404/409` не повторяются.

## Безопасность

- JWT действует один час и подписывается HS256-секретом из `JWT_SECRET`.
- Booking Service и Hotel Service самостоятельно валидируют JWT как Resource Server.
- Используются роли `USER`, `ADMIN` и внутренняя `SERVICE`.
- Административные и внутренние операции дополнительно защищены `@PreAuthorize`.
- Пароли хранятся как BCrypt-хеши и не возвращаются клиенту.
- `.env.local` и другие локальные файлы окружения исключены из Git.

## Ошибки, логирование и трассировка

Booking Service, Hotel Service и собственные ошибки Gateway возвращают единый `ErrorResponse`:

```json
{
  "timestamp": "2026-11-17T20:00:00Z",
  "status": 409,
  "error": "Conflict",
  "message": "Username already exists",
  "path": "/user/register"
}
```

`message` содержит безопасное описание без паролей и внутренних деталей, а `path` — путь исходного запроса.

Gateway принимает клиентский `X-Correlation-Id` или создаёт новый. Тот же идентификатор передаётся по цепочке Gateway → Booking Service → Hotel Service, возвращается в ответах и помещается в MDC бизнес-сервисов. В логах фиксируются переходы состояния бронирования, retry, компенсация и фоновое восстановление.

## Swagger / OpenAPI

Hotel Service:

- Swagger UI: http://localhost:8081/swagger-ui/index.html
- OpenAPI JSON: http://localhost:8081/v3/api-docs

Booking Service:

- Swagger UI: http://localhost:8082/swagger-ui/index.html
- OpenAPI JSON: http://localhost:8082/v3/api-docs

Swagger показывает DTO, параметры, роли, коды ответа и единый формат ошибок бизнес-сервисов.

## Тесты

Полный Maven reactor содержит **205 тестов**:

- Eureka Server — 3;
- API Gateway — 11;
- Hotel Service — 73;
- Booking Service — 118.

Запуск всех тестов из корня проекта:

```powershell
.\mvnw.cmd clean verify
```

Фаза `verify` запускает тесты и Spotless-проверку Java-кода. Отдельно проверить или исправить форматирование можно командами `.\mvnw.cmd spotless:check` и `.\mvnw.cmd spotless:apply`.

Тесты покрывают REST API, пагинацию истории бронирований и каталогов, статистику и фильтрацию загрузки, валидацию, JWT и роли, идемпотентность, параллельные бронирования, подтверждение и компенсацию, retry и timeout, восстановление незавершённых операций, единый формат ошибок, маршрутизацию Gateway и сквозной correlation ID.

### Матрица тестирования

| Область | Основные проверки |
|---|---|
| REST API | позитивные и негативные ответы, DTO, validation, ownership, пагинация и стабильный порядок |
| Security | JWT claims, роли, method security, `401/403` |
| Идемпотентность | повторная доставка, конфликт payload, конкурентные дубликаты |
| Занятость | пересечение дат, параллельные удержания, подтверждение и release |
| Надёжность | ограниченный retry, возрастающий backoff, реальный read timeout |
| Восстановление | compensation, reconciliation, гонки отмены и подтверждения |
| Инфраструктура | Eureka context, Gateway routes, единые ошибки, correlation ID |
| Документация | OpenAPI-контракт Booking Service и Hotel Service |

## Ключевые архитектурные решения

| Решение | Обоснование |
|---|---|
| Отдельная база каждого бизнес-сервиса | сервисы не разделяют таблицы и сохраняют собственную модель данных |
| Локальные транзакции и компенсация | глобальная распределённая транзакция не используется; сбой завершает бронь отменой и release |
| `requestId` в Booking Service | повторная доставка запроса не создаёт второе бронирование |
| `bookingId` в Hotel Service | confirm и release остаются идемпотентными |
| H2 in-memory | соответствует учебному заданию и упрощает локальный запуск |
| Проверка JWT в backend-сервисах | каждый защищённый сервис самостоятельно проверяет токен и роль |
| Пессимистические блокировки | конкурентные операции не создают пересекающиеся удержания одного номера |
