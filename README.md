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
curl -s http://localhost:8080/openapi.json
```

Оба POST возвращают 200 с пустым телом. Фасад читает `requestId` из атрибутов текущего запроса. В демо `meta` считается обязательной непустой строкой, а контекст заполняется после успешной проверки обёртки.

## Как работает эксперимент

- `@UnwrapLoansRequest` включает распаковку для конкретного метода. `RequestBodyAdvice` передаёт метку конвертеру, который просит Jackson сразу прочитать `LoansRequest<StartOnlineProcessBodyDto>`.
- Advice проверяет обёртку через Bean Validation и только затем передаёт DTO стандартному механизму MVC. Это сохраняет пути ошибок, например `data.applicant.name`. MVC применяет `@Valid` к DTO повторно после успешной проверки обёртки.
- Демо-обработчик ошибок принимает `MethodArgumentNotValidException` и как корневую ошибку, и как причину исключения из advice. Порядок существующих обработчиков и привязку валидаторов через `@InitBinder` нужно отдельно проверять при переносе.
- Для экспериментального метода явно указана схема тела. `@Schema(requiredMode = REQUIRED)` дополняет обязательность полей с `@NotBlank`: в проверенной конфигурации одна аннотация Bean Validation давала `minLength`, но поле не попадало в `required`.

## Вывод

Переход на DTO в сигнатуре технически возможен. Его цена в этой реализации — дополнительный конвертер, advice, повторная проверка DTO и отдельное объявление схемы запроса. Для контроллера, который извлекает payload одним обращением, явный `LoansRequest<T>` проще сопровождать. Тесты фиксируют контракт демо и служат образцом для проверки реальных правил монолита.
