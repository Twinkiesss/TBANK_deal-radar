
# Deal Radar

CLI-приложение для поиска лучших предложений на товары.

## MR1 — Один провайдер и модель оффера

Реализованы:

- Загрузка конфигурации из JSON.
- Проверка корректности конфигурации.
- Модель Money с хранением цены в копейках.
- Доменная модель Offer.
- HTTP-клиент на Java HttpClient.
- Интеграция с Provider A.
- Преобразование ответа API в Offer.
- Выбор лучшего доступного предложения.
- Вывод результата в консоль.
- Обязательные тесты MR1.

## Технологии

- Java 25+
- Gradle
- Jackson
- Java HttpClient
- JUnit 5
- AssertJ
- SLF4J

## Запуск

В первом терминале:

```bash
./gradlew runMockServer
```

Во втором терминале:

```bash
./gradlew run --args="--config config/config.example.json --product headphones-x"
```

## Проверка

```bash
./gradlew spotlessApply
./gradlew test
./gradlew check
```

## Денежная модель

Все цены хранятся в целых копейках.

Например:

749050 копеек = 7490.50 RUB.

Для хранения и сравнения денежных значений не используются double и float.

## Архитектура

- config — конфигурация приложения;
- model — доменные модели Money и Offer;
- provider — HTTP-клиент партнёра;
- service — бизнес-логика выбора предложения;
- Main — точка входа CLI.
