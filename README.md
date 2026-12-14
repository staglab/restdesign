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

Метод возвращает `ThreadDumpExecuteResponse`. Для контроллеров с `@WrapLoansResponse` класс `LoansResponseBodyAdvice` добавляет обёртку `LoansSuccessResponse<T>` при записи JSON. Контроллер сохраняет идентификатор запроса в `RequestIdContext`, откуда advice берёт `meta`.

При генерации файла `OpenApiGenTest` подключает `LoansResponseCustomizer`. На этапе обработки операции он получает тип результата из сигнатуры и передаёт параметризованный тип обёртки в `ModelConverters`. На этапе обработки документа регистрирует полученные схемы в `components.schemas`. Описание ошибки 400 остаётся общим.

Пример рассчитан на прямой возврат DTO с кодом 200 и явным `produces = "application/json"`. Для нового контроллера добавьте его в список `controllers` в `OpenApiGenTest`. Отдельный подкласс обёртки для каждого DTO не нужен.
