# Демо оценки кредитного риска

Учебный сервис на Java 25 и Spring Boot принимает заявку из Kafka, загружает финансовый профиль клиента через Spring Data JPA и сохраняет в PostgreSQL оценку с обоснованием. Техподдержка читает профиль клиента и сохранённую оценку заявки через REST. Grafana показывает результаты, длительность расчёта, повторные доставки и ошибки. Профили клиентов синтетические, пороги риска и настройки доступа рассчитаны на локальный показ.

- [Запуск, проверка и остановка стенда](docs/RUNBOOK.md)
- [План реализации, контракт сообщения и примеры расчёта](docs/IMPLEMENTATION_PLAN.md)

## Устройство приложения

![Архитектура проекта](docs/Архитектура%20проекта.png)

Корневой Maven-проект собирает два модуля. В `app` находится приложение скоринга и REST API техподдержки.
Модуль `credit-history-spring-boot-starter` получает кредитную историю из реестра Центрального банка Аргентины (BCRA) по HTTP. Базовый пакет приложения — `org.example.demospringapp`.

| Пакет | Роль |
| --- | --- |
| `listener`, `config` | Приём и проверка события, создание топиков, повторы и публикация в DLT |
| `service`, `model` | Транзакция расчёта, политика риска v2, чтение результатов и типы решений |
| `repository`, `entity` | Доступ через Spring Data JPA, защита от дублей, хранение профиля и снимка оценки |
| `controller`, `dto` | REST для поддержки и контракты обмена |
| `mapper` | MapStruct собирает JPA-сущность оценки из результата расчёта и формирует REST-ответы техподдержки |
| `metrics`, `exception` | Метрики обработки и типы ошибок контракта |

## Стартер кредитной истории

В профиле `demo` приложение вызывает локальный HTTP-сервис с синтетическими отчётами в формате BCRA.
Он входит в Docker Compose. Для запуска из IDEA достаточно поднять Compose и запустить `DemoSpringAppApplication` с JDK 25.
Параметры запуска и ключ API для демо не требуются. [Сквозной пример и переключение на BCRA](docs/RUNBOOK.md#кредитная-история-bcra)

Чтобы подключить клиент в другом проекте Spring Boot 4.2, установите модуль командой
`./mvnw -pl credit-history-spring-boot-starter -am install` и добавьте зависимость.

```xml
<dependency>
    <groupId>org.example</groupId>
    <artifactId>credit-history-spring-boot-starter</artifactId>
    <version>0.0.1-SNAPSHOT</version>
</dependency>
```

Стартер регистрирует бин `org.example.credithistory.CreditHistoryClient`. Метод `history(identification)` принимает
11-значный CUIT, CUIL или CDI и возвращает `Optional<CreditHistoryReport>` с периодами и записями кредиторов.
Документированный ответ 404 даёт пустой результат. Ошибки сети, 5xx и некорректный ответ передаются вызывающему коду
как `RestClientException`. В приложении повторами управляет Kafka. Настройки тайм-аутов берутся из
`RestClient.Builder` Spring Boot. Собственный бин `CreditHistoryClient` замещает автоконфигурацию.

Свойство `credit-history.base-url` по умолчанию указывает на `https://api.bcra.gob.ar`. Демо переопределяет его на
`http://127.0.0.1:18082`. Формат и источники сведений описаны в документации Banco Central de la República Argentina.
[Руководство BCRA, раздел Históricas](https://www.bcra.gob.ar/archivos/Catalogo/Content/files/pdf/central-deudores-v1.pdf#page=7)
