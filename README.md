# Event Sourcing et CQRS avec Axon Framework

Application de démonstration d'un système bancaire implémenté avec les patterns
**Event Sourcing** et **CQRS** (Command Query Responsibility Segregation),
basée sur **Axon Framework 4.13**, **Spring Boot 4.1**, **Java 21** et
**Axon Server** comme bus de messages et event store.

---

## Table des matières

1. [Architecture](#architecture)
2. [Prérequis](#prérequis)
3. [Lancement du projet](#lancement-du-projet)
4. [Structure du projet](#structure-du-projet)
5. [Le côté Command (Write Model)](#le-côté-command-write-model)
6. [Les événements](#les-événements)
7. [Le côté Query (Read Model)](#le-côté-query-read-model)
8. [Scénario de démonstration](#scénario-de-démonstration)
9. [Référence des endpoints API](#référence-des-endpoints-api)
10. [Configuration](#configuration)
11. [Points d'attention](#points-dattention)

---

## Architecture

Le projet sépare strictement l'écriture et la lecture sur deux modèles
indépendants, sans base de données commune :

| Côté | Rôle | Persistance |
|---|---|---|
| Command (`commands/`) | Traduit les intentions métier en commandes, applique les règles dans l'agrégat et publie des événements | Axon Server (event store) |
| Query (`query/`) | Projette les événements en tables relationnelles optimisées pour la lecture | PostgreSQL |

Flux complet d'une commande :

```
Requête HTTP (DTO)
    -> AccountCommandController
    -> Command (AddAccountCommand, CreditAccountCommand, ...)
    -> AccountAggregate (@CommandHandler : validation + AggregateLifecycle.apply)
    -> Événements publiés et persistés dans Axon Server
    -> AccountEventHandler (@EventHandler : projection)
    -> Tables PostgreSQL (account, account_operation)
    -> QueryUpdateEmitter -> clients abonnés en temps réel (SSE)
```

L'état de l'agrégat n'est jamais stocké directement : il est **reconstruit à
chaque accès en rejouant tous ses événements** depuis l'event store. C'est le
principe fondamental de l'event sourcing.

---

## Prérequis

- Java 21
- Docker Desktop (Axon Server, PostgreSQL, pgAdmin)
- Maven ou le wrapper `mvnw` fourni avec le projet

---

## Lancement du projet

### 1. Démarrer l'infrastructure

```bash
docker compose up -d
```

Le fichier `compose.yaml` démarre trois services :

| Service | Image | Ports | Rôle |
|---|---|---|---|
| axonserver | `axoniq/axonserver` | 8024 (API), 8124 (console) | Event store et bus de messages |
| postgres | `postgres` | 5432 | Base `es-accounts_db` pour le read model |
| pgadmin4 | `dpage/pgadmin4` | 8088 | Administration PostgreSQL (med@gmail.com / azer) |

### 2. Vérifier Axon Server

L'interface de management est disponible à l'adresse :

```
http://localhost:8124
```

![Axon Server actif](imgs/axonserver_actif.png)

### 3. Démarrer l'application

```bash
./mvnw spring-boot:run
```

L'application écoute sur le port **8066**.

### 4. Documentation interactive

Une interface Swagger UI est exposée par springdoc :

```
http://localhost:8066/swagger-ui/index.html
```

![Interface Swagger UI](imgs/Capture%20d%E2%80%99%C3%A9cran%202026-11-30%20120638.png)

---

## Structure du projet

```
eventSourcing-cqrs-axon/
├── compose.yaml                              # Axon Server + PostgreSQL + pgAdmin
├── pom.xml                                   # Axon Framework, Spring Boot, JPA, Lombok
└── src/main/java/com/monprojet/eventsourcingcqrsaxon/
    ├── EventSourcingCqrsAxonApplication.java # Point d'entrée Spring Boot
    ├── enums/
    │   └── AccountStatus.java                # CREATED, SUSPENDED, ACTIVATED, BLOCKED
    ├── commands/                             # Write Model
    │   ├── controllers/
    │   │   └── AccountCommandController.java
    │   ├── aggregates/
    │   │   └── AccountAggregate.java
    │   ├── commands/
    │   │   ├── AddAccountCommand.java
    │   │   ├── CreditAccountCommand.java
    │   │   ├── DebitAccountCommand.java
    │   │   └── UpdateAccountStatusCommand.java
    │   └── dtos/
    │       ├── AddNewAccountRequestDTO.java
    │       ├── CreditAccountRequestDTO.java
    │       ├── DebitAccountRequestDTO.java
    │       └── UpdateAccountStatusRequestDTO.java
    ├── events/                               # Événements métier
    │   ├── AccountCreatedEvent.java
    │   ├── AccountActivatedEvent.java
    │   ├── AccountCreditedEvent.java
    │   ├── AccountDebitedEvent.java
    │   └── AccountStatusUpdatedEvent.java
    └── query/                                # Read Model
        ├── controllers/
        │   └── AccountQueryController.java
        ├── dtos/
        │   └── AccountStatementResponseDTO.java
        ├── entities/
        │   ├── Account.java
        │   ├── AccountOperation.java
        │   └── OperationType.java
        ├── handlers/
        │   ├── AccountEventHandler.java      # Projection événements -> PostgreSQL
        │   └── AccountQueryHandler.java      # Réponses aux queries
        ├── queries/
        │   ├── GetAllAccountQuery.java
        │   ├── GetAccountStatementQuery.java
        │   └── WatchEventQuery.java
        └── repository/
            ├── AccountRepository.java
            └── OperationRepository.java
```

---

## Le côté Command (Write Model)

### Le contrôleur REST

`AccountCommandController` reçoit les requêtes HTTP, convertit les DTO en
commandes, les transmet de façon asynchrone via le `CommandGateway`, et expose
également un endpoint de consultation directe de l'event store.

```java
@RestController
@RequestMapping(path = "/commands/accounts")
public class AccountCommandController {

    private final CommandGateway commandGateway;
    private final EventStore eventStore;

    public AccountCommandController(CommandGateway commandGateway, EventStore eventStore) {
        this.commandGateway = commandGateway;
        this.eventStore = eventStore;
    }

    @PostMapping(path = "/add")
    public CompletableFuture<String> addNewAccount(@RequestBody AddNewAccountRequestDTO request) {
        return commandGateway.send(new AddAccountCommand(
                UUID.randomUUID().toString(), // identifiant généré côté serveur
                request.initialBalance(),
                request.currency()
        ));
    }

    @PostMapping("/debit")
    public CompletableFuture<String> debitAccount(@RequestBody DebitAccountRequestDTO request) {
        return commandGateway.send(new DebitAccountCommand(
                request.accountId(), request.amount(), request.currency()));
    }

    @PostMapping("/credit")
    public CompletableFuture<String> creditAccount(@RequestBody CreditAccountRequestDTO request) {
        return commandGateway.send(new CreditAccountCommand(
                request.accountId(), request.amount(), request.currency()));
    }

    @PutMapping("/updateStatus")
    public CompletableFuture<String> updateStatus(@RequestBody UpdateAccountStatusRequestDTO request) {
        return commandGateway.send(new UpdateAccountStatusCommand(
                request.accountId(), request.status()));
    }

    // Relit tous les événements d'un agrégat depuis Axon Server
    @GetMapping("/events/{accountId}")
    public List<Object> eventStore(@PathVariable String accountId) {
        return eventStore.readEvents(accountId)
                .asStream()
                .<Object>map(DomainEventMessage::getPayload)
                .toList();
    }
}
```

### Les commandes

Les commandes sont des objets porteurs d'intention. L'annotation
`@TargetAggregateIdentifier` indique à Axon Framework l'agrégat cible :

```java
@Getter
@AllArgsConstructor
public class CreditAccountCommand {
    @TargetAggregateIdentifier
    private String id;
    private double amount;
    private String currency;
}
```

Les DTOs REST sont des records Java, garantissant l'immutabilité :

```java
public record CreditAccountRequestDTO(String accountId, double amount, String currency) { }

public record AddNewAccountRequestDTO(double initialBalance, String currency) { }

public record UpdateAccountStatusRequestDTO(String accountId, AccountStatus status) { }
```

### L'agrégat

`AccountAggregate` constitue le cœur du write model :

- `@Aggregate` et `@AggregateIdentifier` identifient l'agrégat auprès d'Axon.
- Les `@CommandHandler` valident la commande puis émettent des événements via
  `AggregateLifecycle.apply(...)`. L'état n'est jamais modifié directement dans
  un command handler.
- Les `@EventSourcingHandler` rejouent les événements pour reconstruire l'état
  courant. C'est ce mécanisme qui rend l'event sourcing possible : à chaque
  rechargement, l'agrégat repart de zéro et réapplique tout son historique.

```java
@Slf4j
@Aggregate
public class AccountAggregate {

    @AggregateIdentifier
    private String accountId;
    private double balance;
    private String currency;
    private AccountStatus status;

    // Création : deux événements appliqués (création puis activation)
    @CommandHandler
    public AccountAggregate(AddAccountCommand command) {
        if (command.getInitialBalance() <= 6)
            throw new IllegalArgumentException("Balance must be positive");
        AggregateLifecycle.apply(new AccountCreatedEvent(
                command.getId(), command.getInitialBalance(),
                AccountStatus.CREATED, command.getCurrency()));
        AggregateLifecycle.apply(new AccountActivatedEvent(
                command.getId(), AccountStatus.ACTIVATED));
    }

    @CommandHandler
    public void handleCommand(CreditAccountCommand command) {
        if (!status.equals(AccountStatus.ACTIVATED))
            throw new RuntimeException(
                "This account can not be debited because of the account is not activated. "
                + "The current status is " + status);
        if (command.getAmount() <= 0)
            throw new IllegalArgumentException("Amount must be positive");
        AggregateLifecycle.apply(new AccountCreditedEvent(
                command.getId(), command.getAmount(), command.getCurrency()));
    }

    @CommandHandler
    public void handleCommand(DebitAccountCommand command) {
        if (!status.equals(AccountStatus.ACTIVATED))
            throw new RuntimeException(
                "This account can not be debited because of the account is not activated. "
                + "The current status is " + status);
        if (balance < command.getAmount())
            throw new IllegalArgumentException("Balance not sufficient exception");
        if (command.getAmount() <= 0)
            throw new IllegalArgumentException("Amount must be positive");
        AggregateLifecycle.apply(new AccountDebitedEvent(
                command.getId(), command.getAmount(), command.getCurrency()));
    }

    @CommandHandler
    public void handleCommand(UpdateAccountStatusCommand command) {
        if (command.getStatus() == status)
            throw new RuntimeException(
                "this account " + command.getId() + " is already " + command.getStatus());
        AggregateLifecycle.apply(new AccountStatusUpdatedEvent(
                command.getId(), command.getStatus()));
    }

    // ----- Event Sourcing Handlers : reconstruction de l'état -----

    @EventSourcingHandler
    public void on(AccountCreatedEvent event) {
        this.accountId = event.getAccountId();
        this.balance = event.getInitialBalance();
        this.currency = event.getCurrency();
        this.status = event.getStatus();
    }

    @EventSourcingHandler
    public void on(AccountCreditedEvent event) {
        this.accountId = event.getAccountId();
        this.balance = this.balance + event.getAmount();
    }

    @EventSourcingHandler
    public void on(AccountDebitedEvent event) {
        this.accountId = event.getAccountId();
        this.balance = this.balance + event.getAmount();
    }

    @EventSourcingHandler
    public void on(AccountActivatedEvent event) {
        this.accountId = event.getAccountId();
        this.status = event.getStatus();
    }

    @EventSourcingHandler
    public void on(AccountStatusUpdatedEvent event) {
        this.accountId = event.getAccountId();
        this.status = event.getStatus();
    }
}
```

---

## Les événements

Les événements sont des faits métier passés et immuables. Exemple type :

```java
@Getter
@AllArgsConstructor
@NoArgsConstructor
public class AccountCreatedEvent {
    private String accountId;
    private double initialBalance;
    private AccountStatus status;
    private String currency;
}
```

| Événement | Commande déclenchante | Effet |
|---|---|---|
| `AccountCreatedEvent` | `AddAccountCommand` | Solde initial, devise, statut CREATED |
| `AccountActivatedEvent` | `AddAccountCommand` (automatique) | Statut ACTIVATED |
| `AccountCreditedEvent` | `CreditAccountCommand` | Solde + amount |
| `AccountDebitedEvent` | `DebitAccountCommand` | Solde - amount |
| `AccountStatusUpdatedEvent` | `UpdateAccountStatusCommand` | Changement de statut |

Une création de compte produit donc systématiquement **deux événements**
(`AccountCreatedEvent` puis `AccountActivatedEvent`), ce qui rend le compte
immédiatement opérationnel pour les opérations de crédit et de débit.

---

## Le côté Query (Read Model)

### Projection des événements vers PostgreSQL

`AccountEventHandler` écoute les mêmes événements et les projette dans des
tables JPA dédiées à la lecture. Chaque table est indépendante de l'event
store, ce qui permet des requêtes SQL performantes sans toucher à Axon Server.

```java
@Component
@Slf4j
public class AccountEventHandler {

    private final AccountRepository accountRepository;
    private final OperationRepository operationRepository;
    private final QueryUpdateEmitter queryUpdateEmitter;

    // Création du compte en base de lecture
    @EventHandler
    public void on(AccountCreatedEvent event, EventMessage eventMessage) {
        Account account = Account.builder()
                .id(event.getAccountId())
                .balance(event.getInitialBalance())
                .currency(event.getCurrency())
                .status(event.getStatus())
                .createdAt(eventMessage.getTimestamp())
                .build();
        accountRepository.save(account);
    }

    // Activation / changement de statut
    @EventHandler
    public void on(AccountStatusUpdatedEvent event) {
        Account account = accountRepository.findById(event.getAccountId()).get();
        account.setStatus(event.getStatus());
        accountRepository.save(account);
    }

    // Débit : enregistre l'opération et met à jour le solde
    @EventHandler
    public void on(AccountDebitedEvent event, EventMessage eventMessage) {
        Account account = accountRepository.findById(event.getAccountId()).get();
        AccountOperation operation = AccountOperation.builder()
                .date(eventMessage.getTimestamp())
                .amount(event.getAmount())
                .type(OperationType.DEBIT)
                .account(account)
                .build();
        operationRepository.save(operation);
        account.setBalance(account.getBalance() - operation.getAmount());
        accountRepository.save(account);
        queryUpdateEmitter.emit(e -> true, operation);
    }

    // Crédit : symétrique au débit
    @EventHandler
    public void on(AccountCreditedEvent event, EventMessage eventMessage) {
        Account account = accountRepository.findById(event.getAccountId()).get();
        AccountOperation operation = AccountOperation.builder()
                .date(eventMessage.getTimestamp())
                .amount(event.getAmount())
                .type(OperationType.CREDIT)
                .account(account)
                .build();
        operationRepository.save(operation);
        account.setBalance(account.getBalance() + operation.getAmount());
        accountRepository.save(account);
        queryUpdateEmitter.emit(e -> true, operation);
    }
}
```

### Les entités JPA

```java
@Entity
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Account {
    @Id
    private String id;
    private Instant createdAt;
    private double balance;
    @Enumerated(EnumType.STRING)
    private AccountStatus status;
    private String currency;
}
```

```java
@Entity
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class AccountOperation {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Instant date;
    private double amount;
    private String currency;
    @Enumerated(EnumType.STRING)
    private OperationType type;          // DEBIT ou CREDIT
    @ManyToOne
    private Account account;
}
```

### Les query handlers

Les `@QueryHandler` répondent aux requêtes en lisant directement PostgreSQL,
sans jamais solliciter l'event store :

```java
@Service
@Slf4j
public class AccountQueryHandler {

    private final AccountRepository accountRepository;
    private final OperationRepository operationRepository;

    @QueryHandler
    public List<Account> on(GetAllAccountQuery query) {
        return accountRepository.findAll();
    }

    @QueryHandler
    public AccountStatementResponseDTO on(GetAccountStatementQuery query) {
        Account account = accountRepository.findById(query.getAccountId()).get();
        List<AccountOperation> operations =
                operationRepository.findByAccountId(query.getAccountId());
        return new AccountStatementResponseDTO(account, operations);
    }
}
```

### Le contrôleur de requêtes et les subscriptions

`AccountQueryController` expose trois endpoints de lecture, dont une
**subscription query** diffusée en Server-Sent Events (SSE) : le client
reçoit d'abord l'état initial puis chaque nouvelle opération en temps réel,
grâce au `QueryUpdateEmitter` appelé dans `AccountEventHandler`.

```java
@RestController
@RequestMapping("/query/accounts")
@CrossOrigin("*")
public class AccountQueryController {

    private final QueryGateway queryGateway;

    public AccountQueryController(QueryGateway queryGateway) {
        this.queryGateway = queryGateway;
    }

    @GetMapping("/all")
    public CompletableFuture<List<Account>> getAllAccounts() {
        return queryGateway.query(new GetAllAccountQuery(),
                ResponseTypes.multipleInstancesOf(Account.class));
    }

    @GetMapping("/accountStatement/{accountId}")
    public AccountStatementResponseDTO getAccountStatement(@PathVariable String accountId) {
        return queryGateway.query(new GetAccountStatementQuery(accountId),
                ResponseTypes.instanceOf(AccountStatementResponseDTO.class)).join();
    }

    @GetMapping(value = "/watch/{accountId}", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<AccountOperation> watch(@PathVariable String accountId) {
        SubscriptionQueryResult<AccountOperation, AccountOperation> result =
                queryGateway.subscriptionQuery(new WatchEventQuery(accountId),
                        ResponseTypes.instanceOf(AccountOperation.class),
                        ResponseTypes.instanceOf(AccountOperation.class));
        return result.initialResult().concatWith(result.updates());
    }
}
```

---

## Scénario de démonstration

Le déroulé ci-dessous correspond à une session réelle de l'application,
dans l'ordre chronologique.

### Étape 1 - Infrastructure

Démarrer Axon Server, PostgreSQL et pgAdmin via `docker compose up -d`, puis
lancer l'application sur le port 8066.

![Axon Server actif](imgs/axonserver_actif.png)

### Étape 2 - Vérification de la base de données

pgAdmin (http://localhost:8088) permet de visualiser les tables créées
automatiquement par Hibernate (`ddl-auto=update`) : `account`,
`account_operation` et la table de jointure `account_account_operation`.

![Tables dans pgAdmin](imgs/database_pgmyadmin.png)

### Étape 3 - Création d'un compte

Appel de `POST /commands/accounts/add`. L'agrégat applique
`AccountCreatedEvent` puis `AccountActivatedEvent` ; les deux événements sont
persistés dans Axon Server et projetés dans PostgreSQL.

Requête :

```bash
curl -X POST http://localhost:8066/commands/accounts/add \
  -H "Content-Type: application/json" \
  -d '{"initialBalance": 1000.0, "currency": "EUR"}'
```

Réponse : l'identifiant UUID généré pour le compte.

![Compte créé](imgs/AccountCreated.png)

### Étape 4 - Consultation de l'event store

`GET /commands/accounts/events/{accountId}` relit directement les événements
stockés dans Axon Server pour un agrégat donné. On y retrouve
l'historique complet : création puis activation.

Requête :

```bash
curl http://localhost:8066/commands/accounts/events/{accountId}
```

![Événements de activation du compte](imgs/getEventsAccountActivated.png)

![Événements par identifiant](imgs/getEventsID.png)

### Étape 5 - Opération de crédit

`POST /commands/accounts/credit` émet `AccountCreditedEvent`. Le read model
crée une ligne `AccountOperation` (type CREDIT) et incrémente le solde.

Requête :

```bash
curl -X POST http://localhost:8066/commands/accounts/credit \
  -H "Content-Type: application/json" \
  -d '{"accountId": "<uuid>", "amount": 250.0, "currency": "EUR"}'
```

![Crédit réussi](imgs/CreditSucces.png)

### Étape 6 - Opération de débit

`POST /commands/accounts/debit` émet `AccountDebitedEvent`. Le read model crée
une opération DEBIT et décrémente le solde. L'agrégat vérifie au préalable le
statut ACTIVATED et la suffisance du solde.

Requête :

```bash
curl -X POST http://localhost:8066/commands/accounts/debit \
  -H "Content-Type: application/json" \
  -d '{"accountId": "<uuid>", "amount": 100.0, "currency": "EUR"}'
```

![Débit réussi](imgs/DebitSuccess.png)

### Étape 7 - Suspension du compte

`PUT /commands/accounts/updateStatus` émet `AccountStatusUpdatedEvent` et fait
passer le compte au statut SUSPENDED. Toute opération de crédit ou de débit
ultérieure sera rejetée par l'agrégat.

Requête :

```bash
curl -X PUT http://localhost:8066/commands/accounts/updateStatus \
  -H "Content-Type: application/json" \
  -d '{"accountId": "<uuid>", "status": "SUSPENDED"}'
```

![Statut du compte passé à SUSPENDED](imgs/AccountUpdated_SUSPENDED.png)

### Étape 8 - Consultation côté lecture

Le read model est interrogé via les endpoints `/query/accounts`. On peut
lister tous les comptes, obtenir le relevé détaillé d'un compte (solde +
historique des opérations), ou s'abonner en temps réel aux nouvelles
opérations via SSE.

Requête :

```bash
curl http://localhost:8066/query/accounts/all
curl http://localhost:8066/query/accounts/accountStatement/{accountId}
curl http://localhost:8066/query/accounts/watch/{accountId}   # flux SSE
```

![Requête de lecture de tous les comptes](imgs/queryAllpartie_lecture.png)

---

## Référence des endpoints API

### Command (write model) - `/commands/accounts`

| Méthode | Endpoint | Description |
|---|---|---|
| POST | `/add` | Crée et active un compte |
| POST | `/debit` | Débite un compte |
| POST | `/credit` | Crédite un compte |
| PUT | `/updateStatus` | Change le statut (CREATED, SUSPENDED, ACTIVATED, BLOCKED) |
| GET | `/events/{accountId}` | Liste les événements de l'event store |

### Query (read model) - `/query/accounts`

| Méthode | Endpoint | Description |
|---|---|---|
| GET | `/all` | Liste tous les comptes |
| GET | `/accountStatement/{accountId}` | Compte + liste de ses opérations |
| GET | `/watch/{accountId}` | Flux SSE des opérations en temps réel |

---

## Configuration

`src/main/resources/application.properties` :

```properties
spring.application.name=eventSourcing-cqrs-axon
server.port=8066

spring.datasource.url=${DB_URL:jdbc:postgresql://localhost:5432/es-accounts_db}
spring.datasource.username=admin
spring.datasource.password=1234
spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.PostgreSQLDialect
spring.jpa.hibernate.ddl-auto=update
spring.jpa.hibernate.show-sql=true

axon.serializer.events=jackson
axon.serializer.messages=xstream
axon.serializer.general=jackson
```

Points clés :

- Le port applicatif est **8066**.
- La datasource pointe vers PostgreSQL ; l'URL peut être surchargée via la
  variable d'environnement `DB_URL`.
- `ddl-auto=update` crée/met à jour automatiquement les tables du read model.
- Axon Server est contacté sur ses ports par défaut (8124 gRPC, 8024 HTTP).

---

## Points d'attention

- **Solde du débit dans l'agrégat** : le `@EventSourcingHandler` de
  `AccountDebitedEvent` applique `balance + amount` au lieu de
  `balance - amount` dans `AccountAggregate`. Le read model, lui, soustrait
  correctement. Après un rechargement de l'agrégat depuis l'event store, les
  débits peuvent donc être comptés à tort. À corriger en remplaçant `+` par `-`.
- **Validation de création** : le test `initialBalance <= 6` est probablement
  une erreur de frappe pour `<= 0` (un dépôt initial de 5 est refusé alors
  qu'il est positif).
- **Gestion d'erreurs** : `AccountCommandController` renvoie les exceptions
  avec le statut HTTP 500 via un `@ExceptionHandler` générique ; des codes
  plus précis (400, 404, 409) seraient préférables.
- **Sécurité** : aucun mécanisme d'authentification n'est implémenté ; il
  s'agit d'un projet de démonstration pédagogique.
- **Message d'erreur crédit** : le handler de `CreditAccountCommand` réutilise
  le message prévu pour le débit (« can not be debited »).

---

## Licence

Projet de démonstration à but pédagogique.
