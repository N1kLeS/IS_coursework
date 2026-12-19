workspace "ITMO Bet" "Архитектура платформы прогнозов на учебные события." {
    !impliedRelationships false

    model {
        student = person "Студент" "Смотрит события и делает ставки."
        admin = person "Администратор" "Ведёт дисциплины и события."

        betSystem = softwareSystem "ITMO Bet" "Прогнозы на учебные события, ставки и расчёт результатов." {
            web = container "Веб-интерфейс" "Каталог, ставки и управление." "React" {
                tags "WebApp"
            }
            betApi = container "ITMO Bet Backend" "Ставки и расчёт результатов." "Spring Boot" {
                controller = component "REST API" "Обрабатывает HTTP-запросы." "Spring MVC, Spring Security"
                consumer = component "Kafka Consumer" "Обрабатывает учебные факты." "Spring Kafka"
                scheduler = component "Планировщик" "Закрывает приём ставок." "Spring Scheduling"
                betService = component "Прогнозы и ставки" "Публикуют события и рассчитывают ставки." "Spring"
                betRepo = component "Репозитории Bet" "Вызывают функции БД." "JPA, JDBC"
            }
            betDb = container "ITMO Bet DB" "Ставки, балансы и журнал." "PostgreSQL" {
                tags "Database"
            }
        }

        studentSystem = softwareSystem "Student Service" "Учебные справочники и подтверждённые учебные факты." {
            tags "External"
            studentApi = container "Student Service API" "Справочники и приём фактов." "Spring Boot" {
                catalogApi = component "API справочников" "Учебный календарь и справочники." "Spring MVC"
                factsApi = component "API фактов" "Принимает факты генератора." "Spring MVC"
                studentLogic = component "Учебные сервисы" "Проверяют и сохраняют факты." "Spring"
                studentRepo = component "Репозитории Student" "Читают и сохраняют данные." "JPA, PL/pgSQL"
                publisher = component "Публикатор фактов" "Отправляет факты в Kafka." "Spring Kafka"
            }
            studentDb = container "Student DB" "Учебные данные и очередь фактов." "PostgreSQL" {
                tags "Database"
            }
        }

        generator = softwareSystem "Генератор фактов" "Имитирует учебный процесс." {
            tags "External"
        }
        messaging = softwareSystem "Обмен фактами" "Передаёт подтверждённые учебные факты." {
            topic = container "Учебные факты" "Сообщения для ITMO Bet." "Apache Kafka" {
                tags "MessageBroker"
            }
        }

        student -> betSystem "Смотрит события и делает ставки"
        admin -> betSystem "Ведёт дисциплины и события"
        betSystem -> studentSystem "Запрашивает справочники" "REST"
        studentSystem -> betSystem "Передаёт учебные факты" "Kafka"
        generator -> studentSystem "Передаёт учебные факты" "REST"

        student -> web "Смотрит события и делает ставки" "HTTPS"
        admin -> web "Открывает админ-панель" "HTTPS"
        web -> betApi "Отправляет запросы" "REST/HTTPS"
        betApi -> betDb "Вызывает функции БД" "JDBC"
        betApi -> studentApi "Запрашивает справочники" "REST/HTTPS"
        studentApi -> studentDb "Сохраняет данные" "JDBC"
        generator -> studentApi "Отправляет факты" "REST"
        studentApi -> topic "Публикует факты" "Kafka" {
            tags "TopicsOverview"
        }
        betApi -> topic "Читает факты" "Kafka" {
            tags "TopicsOverview"
        }

        web -> controller "Вызывает API" "REST/HTTPS"
        controller -> betService "Передаёт команды и запросы"
        consumer -> topic "Читает сообщения" "Kafka"
        consumer -> betService "Передаёт учебный факт"
        scheduler -> betService "Закрывает приём"
        betService -> betRepo "Вызывает операции хранения"
        betService -> studentApi "Запрашивает справочники" "REST/HTTPS"
        betRepo -> betDb "Вызывает функции БД" "JDBC"

        betApi -> catalogApi "Запрашивает справочники" "REST/HTTPS"
        generator -> factsApi "Передаёт учебный факт" "REST"
        catalogApi -> studentLogic "Запрашивает данные"
        factsApi -> studentLogic "Передаёт факт"
        studentLogic -> studentRepo "Читает данные и сохраняет факт"
        studentRepo -> studentDb "Выполняет запросы" "JDBC"
        publisher -> studentRepo "Выбирает факты"
        publisher -> topic "Публикует учебный факт" "Kafka"

        betDb -> betApi "Возвращает результат создания ставки" "JDBC" {
            tags "Response"
        }

        deploymentEnvironment "Helios" {
            deploymentNode "Устройство пользователя" "Клиент ITMO Bet." "Веб-браузер" {
                containerInstance web
            }
            deploymentNode "Helios" "Демонстрационное окружение." "Сервер" {
                deploymentNode "Приложения" "Серверные процессы проекта." "Java" {
                    containerInstance betApi
                    containerInstance studentApi
                    softwareSystemInstance generator
                }
                deploymentNode "Брокер" "Доставка учебных фактов." "Apache Kafka" {
                    containerInstance topic
                }
                deploymentNode "СУБД" "Раздельные схемы или базы проекта." "PostgreSQL" {
                    containerInstance betDb
                    containerInstance studentDb
                }
            }
        }
    }

    views {
        systemContext betSystem "01-context" "Системный контекст ITMO Bet." {
            include student admin betSystem studentSystem generator
            autoLayout lr 115 85
        }

        container betSystem "02-containers" "Контейнеры ITMO Bet и внешние зависимости." {
            include student admin web betApi betDb studentApi topic
            exclude "relationship.tag==Response"
            autoLayout lr 115 85
        }

        component betApi "03-bet-backend" "Компоненты ITMO Bet Backend." {
            include web controller consumer scheduler betService betRepo betDb studentApi topic
            exclude "relationship.tag==TopicsOverview"
            autoLayout lr 115 85
        }

        component studentApi "04-student-service" "Компоненты Student Service." {
            include betApi generator catalogApi factsApi studentLogic studentRepo publisher studentDb topic
            exclude "relationship.tag==TopicsOverview"
            autoLayout lr 115 85
        }

        deployment * "Helios" "05-helios" "Проектное размещение на Helios." {
            include *
            exclude "relationship.tag==Response"
            autoLayout lr 115 85
        }

        dynamic betSystem "06-create-bet" "Пользователь размещает ставку." {
            web -> betApi "Передаёт сумму, исход и UUID запроса"
            betApi -> betDb "Вызывает place_stake"
            betDb -> betApi "Возвращает результат после commit"
            autoLayout lr 170 90
        }

        styles {
            element "Element" {
                shape RoundedBox
                fontSize 25
                width 375
                height 205
            }
            element "Person" {
                shape Person
                background #08427b
                color #ffffff
            }
            element "Software System" {
                background #1168bd
                color #ffffff
                stroke #0b4f91
            }
            element "External" {
                background #8c8596
                color #ffffff
                stroke #6c6577
            }
            element "Container" {
                background #28a4d9
                color #10384a
                stroke #1f8fbd
            }
            element "WebApp" {
                shape WebBrowser
            }
            element "Database" {
                shape Cylinder
            }
            element "MessageBroker" {
                shape Pipe
                background #ffc0cb
                color #40252b
            }
            element "Component" {
                shape Component
                background #5cb9e1
                color #10384a
                stroke #1f8fbd
            }
            element "Boundary" {
                color #40556a
                stroke #667b8c
            }
            element "Deployment Node" {
                background #ffffff
                color #314858
                stroke #8998a5
            }
            relationship "Relationship" {
                color #656565
                thickness 2
                routing Orthogonal
                fontSize 21
                width 235
            }
            relationship "Response" {
                style dashed
            }
        }

        properties {
            "structurizr.sort" "key"
            "structurizr.title" "false"
            "structurizr.description" "false"
            "structurizr.metadata" "false"
        }
    }
}
