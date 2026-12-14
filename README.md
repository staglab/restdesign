# Spring MVC: тело запроса `LoansRequest<T>`

Демо сравнивает два способа принять JSON с полями `data` и `meta` и передать в фасад DTO. Версии проекта заданы в `pom.xml`: Spring Boot 3.5.14, Spring Framework 6.2.19, Java 17 и springdoc 2.8.6.

## Запуск

С JDK 17 и доступом к Maven Central:

```sh
mvn test
mvn spring-boot:run
```

```sh
body='{"data":{"agreementId":"a-42","applicant":{"name":"Ann"}},"meta":"r-1"}'
for path in /baseline/startAgreementOnlineProcess /startAgreementOnlineProcess; do
  curl -i -H 'Content-Type: application/json' --data "$body" "http://localhost:8080$path"
done
curl -s http://localhost:8080/openapi/openapi.json
```

Оба POST возвращают 200 с пустым телом. Фасад читает `requestId` из атрибутов текущего запроса. В демо `meta` считается обязательной непустой строкой, а контекст заполняется после успешной проверки обёртки.

## Генерация OpenAPI

```sh
mvn -Dtest=OpenApiGenTest test
```

`OpenApiGenTest` получает спецификацию через MockMvc и сохраняет её в `target/openapi/openapi.json` после проверки обеих POST-операций. Тест сверяет схему запроса, отсутствие тела у ответа 200 и структуру ошибки 400. Он также выполняется при обычном `mvn test`.

Откройте Swagger UI по адресу `http://localhost:8080/swagger-ui.html`. Приложение раздаёт проверенный файл из `target/openapi/`, а UI загружает его с `/openapi/openapi.json`. Springdoc генерирует схему только в тестовом контексте. Запускайте приложение из корня проекта, чтобы путь к файлу разрешался относительно него. После `mvn clean` или изменения API запустите генератор снова.

## Как работает эксперимент

- `@UnwrapLoansRequest` включает распаковку для конкретного метода. `RequestBodyAdvice` передаёт метку конвертеру, который просит Jackson сразу прочитать `LoansRequest<StartOnlineProcessBodyDto>`.
- Advice проверяет обёртку через Bean Validation и только затем передаёт DTO стандартному механизму MVC. Это сохраняет пути ошибок, например `data.applicant.name`. MVC применяет `@Valid` к DTO повторно после успешной проверки обёртки.
- Демо-обработчик ошибок принимает `MethodArgumentNotValidException` и как корневую ошибку, и как причину исключения из advice. Порядок существующих обработчиков и привязку валидаторов через `@InitBinder` нужно отдельно проверять при переносе.
- Для экспериментального метода явно указана схема тела. `@Schema(requiredMode = REQUIRED)` дополняет обязательность полей с `@NotBlank`: в проверенной конфигурации одна аннотация Bean Validation давала `minLength`, но поле не попадало в `required`.

## Вывод

Переход на DTO в сигнатуре технически возможен. Его цена в этой реализации — дополнительный конвертер, advice, повторная проверка DTO и отдельное объявление схемы запроса. Для контроллера, который извлекает payload одним обращением, явный `LoansRequest<T>` проще сопровождать. Тесты фиксируют контракт демо и служат образцом для проверки реальных правил монолита.

## Генерация схемы успешного ответа

`POST /threaddump/execute` имитирует вызов и возвращает переданный список узлов. Дампы потоков не снимаются.

```sh
curl -s -H 'Content-Type: application/json' \
  -d '{"meta":"r-1","data":{"nodes":["node-1"]}}' \
  http://localhost:8080/threaddump/execute
```

Метод возвращает `ThreadDumpExecuteResponse`. Для контроллеров с `@V3Api` класс `LoansResponseBodyAdvice` добавляет обёртку `SuccessResponse<T>` при записи JSON. Контроллер сохраняет идентификатор запроса в `RequestIdContext`, откуда advice берёт значение для `meta.requestId`. Класс `SuccessResponse<T>` наследует поле `meta` от `LoansResponse`. Вложенный класс `LoansResponse.Meta` содержит строковое поле `requestId`. В запросе `meta` остаётся строкой.

### Ответы String и void

У всех трёх методов [ThreadDumpController](src/main/java/demo/loans/threaddump/ThreadDumpController.java) общий маркер [@V3Api](src/main/java/demo/loans/web/V3Api.java) и одинаковый формат запроса.

```sh
body='{"meta":"r-1","data":{"nodes":["node-1","node-2"]}}'
curl -i -H 'Content-Type: application/json' -d "$body" http://localhost:8080/threaddump/preview
curl -i -H 'Content-Type: application/json' -d "$body" http://localhost:8080/threaddump/validate
```

| POST | Тип результата | Ответ при успешной проверке |
| --- | --- | --- |
| `/threaddump/execute` | `ThreadDumpExecuteResponse` | HTTP 200, в `data` объект с полями `nodes`, `dumpId` и `nodeCount` |
| `/threaddump/preview` | `String` | HTTP 200, `{"meta":{"requestId":"r-1"},"data":"node-1, node-2"}` |
| `/threaddump/validate` | `void` | HTTP 200, `{"meta":{"requestId":"r-1"}}` |

Для `String` Spring MVC выбирает `StringHttpMessageConverter` до вызова `LoansResponseBodyAdvice`. Этот конвертер принимает строку, поэтому advice сериализует обёртку в JSON через `ObjectMapper`. В OpenAPI тип поля `data` определяется из сигнатуры и равен `string`.

Для `void` в контроллере с `@V3Api` метод сохраняет идентификатор запроса и завершается без возвращаемого значения. В `SuccessResponse` аннотация `@JsonInclude(NON_NULL)` на поле `data` исключает его из JSON при значении `null`. Springdoc по умолчанию опускает тело ответа для `void`, поэтому кастомайзер добавляет `application/json` и ссылку на `#/components/schemas/SuccessResponse`. Эта схема строится по базовому классу `LoansResponse` и содержит только `meta`. Для `String` и DTO поле `data` остаётся обязательным в OpenAPI. Методы `void` без `@V3Api` по-прежнему возвращают пустое тело.

### Как springdoc определяет тип `data` без `@ApiResponse200`

Для [ThreadDumpController](src/main/java/demo/loans/threaddump/ThreadDumpController.java) источником типа `data` служит сигнатура метода `execute`. Springdoc не выполняет метод и не видит, как `LoansResponseBodyAdvice` изменяет тело ответа. Поэтому при генерации спецификации [OpenApiGenTest](src/test/java/demo/loans/openapi/OpenApiGenTest.java) подключает [LoansResponseCustomizer](src/test/java/demo/loans/openapi/LoansResponseCustomizer.java). Один класс реализует два интерфейса springdoc.

1. **Springdoc** создаёт для операции ответ `200` с описанием `OK`. Для `application/json` исходная схема указывает на `ThreadDumpExecuteResponse`.
2. **OperationCustomizer** получает операцию и `HandlerMethod`. Он проверяет маркер `@V3Api` на контроллере и наличие ответа `200`. Методы, которые уже возвращают `LoansResponse` или его наследника, пропускаются.
3. **ResolvableType** извлекает тип результата из сигнатуры и подставляет его вместо `T` в `SuccessResponse<T>`. Для `execute` получается `SuccessResponse<ThreadDumpExecuteResponse>`. В Java такой параметризованный тип нельзя передать в `@Schema(implementation = ...)` через литерал класса. Здесь его можно построить программно без отдельного подкласса.
4. **ModelConverters** строит схему обёртки и связанные модели для OpenAPI 3.1. Кастомайзер заменяет схему JSON-тела ответа `200` ссылкой на обёртку и сохраняет модели до обработки документа. Описание ответа и схема ошибки `400` остаются прежними.
5. **OpenApiCustomizer** добавляет сохранённые модели в `components.schemas` через `putIfAbsent`. При совпадении имён сохраняется уже зарегистрированная схема.

В результате в спецификации появляются две последовательные ссылки.

```yaml
# Фрагмент POST /threaddump/execute
responses:
  '200':
    description: OK
    content:
      application/json:
        schema:
          $ref: '#/components/schemas/SuccessResponseThreadDumpExecuteResponse'
```

```yaml
components:
  schemas:
    SuccessResponseThreadDumpExecuteResponse:
      type: object
      required: [data, meta]
      properties:
        meta:
          $ref: '#/components/schemas/Meta'
        data:
          $ref: '#/components/schemas/ThreadDumpExecuteResponse'
    Meta:
      type: object
      required: [requestId]
      properties:
        requestId:
          type: string
```

### Когда можно убрать `@ApiResponse200`

Если аннотация нужна только для указания типа `data`, её можно убрать вместе с отдельным подклассом обёртки после подключения кастомайзера. Если аннотация также задаёт описание «Успешный ответ на запрос», при удалении оно заменится на стандартное `OK`. Чтобы сохранить текст, оставьте описание в метааннотации `@ApiResponse` и проверьте результат генерации. Кастомайзер заменяет даже явно заданную схему JSON-ответа `200`, поэтому перед переносом проверьте методы с индивидуальным `content`.

### Как подключить новый контроллер и проверить результат

1. Добавьте `@V3Api` на контроллер. Для JSON-ответа возвращайте DTO или строку напрямую и задайте `produces = "application/json"`. Для заполнения `meta` сохраните идентификатор запроса в `RequestIdContext`.
2. Добавьте контроллер в `@WebMvcTest(controllers = ...)` в `OpenApiGenTest`. В текущем примере кастомайзер обрабатывает только `200` и `application/json`. Для `ResponseEntity<T>` потребуется отдельно извлечь тип тела.
3. Запустите `mvn test`. В `target/openapi/openapi.json` проследите обе ссылки от ответа операции до DTO. Для `ThreadDumpExecuteResponse` тест проверяет в том числе `pattern` у `dumpId`, а также `format: int64` и `minimum: 1` у `nodeCount`.
4. Сравните спецификацию с фактическим JSON через MockMvc по образцу [EnvelopeContractTest](src/test/java/demo/loans/contract/EnvelopeContractTest.java). Проверьте, что успешный ответ содержит `meta` и `data`, а ошибка валидации сохраняет собственную структуру.
