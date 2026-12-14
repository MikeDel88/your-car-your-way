# Plan de réalisation de la PoC du chatbot d'assistance (US-30)

Ce document est la feuille de route pour construire une PoC du chatbot d'assistance (US-30), conforme au diagramme de séquence du §10 de la `Proposition-architecture.md` : un backend Spring AI adossé à une vraie base **PostgreSQL**, et un **front Angular minimal** simulant un client qui dialogue avec le chatbot. L'installation et la configuration du moteur LLM local (Ollama + Spring AI) sont déjà couvertes par `PoC-Chatbot-Setup.md` et ne sont pas répétées ici.

## 1. Objectif et périmètre

La PoC doit démontrer, via une interface de chat utilisable à la souris/clavier, les 3 cas d'usage de l'US-30 :

1. **Question FAQ générale** (ex. conditions d'annulation, documents obligatoires US-24) → réponse directe générée par le LLM.
2. **Question sur le statut d'une réservation** → appel function-calling vers PostgreSQL (recherche de la réservation en cours du compte connecté), puis réponse du LLM intégrant ce statut.
3. **Question hors périmètre** :
   - si une agence est identifiable (via la réservation en cours) → la réponse propose directement l'email et le téléphone de cette agence (table agence, PostgreSQL) ;
   - sinon → la réponse simule un transfert vers le formulaire de contact support (US-28), sans perte du contexte de la conversation.

**Hors périmètre de cette PoC** (à traiter plus tard, pas ici) :
- Accessibilité clavier/lecteur d'écran (US-27) : le front Angular de la PoC est un client de démonstration minimal, pas la SPA cible conforme WCAG 2.1 AA.
- Vrais microservices Réservation et Catalogue & Tarification, architecture multi-région : la PoC utilise une seule base PostgreSQL locale, partagée, sans découpage par service ni par région.
- Recherche sémantique (RAG / `VectorStore`), garde-fous avancés de modération.
- Authentification (Keycloak) : pas d'écran de connexion — le front simule un client déjà identifié via un compte fixe (`ACCOUNT`) codé en dur, chargé en base au démarrage (§4).

## 2. Pré-requis

- **LLM local** : suivre `PoC-Chatbot-Setup.md` (Ollama, modèle `llama3.2:3b`, dépendance `spring-ai-ollama-spring-boot-starter`). Ollama est conteneurisé au même titre que les autres services (cf. §10/§12) : un service `ollama` dans `docker-compose.yml`, et un service `ollama-pull` qui télécharge automatiquement le modèle au premier démarrage.
- **Docker Desktop** : seul pré-requis pour lancer la base PostgreSQL, le backend et le front — plus besoin d'installer PostgreSQL ni Node.js en local une fois les Dockerfile/`docker-compose.yml` en place (cf. §12).
- **Frontend (scaffold initial uniquement)** : Node.js LTS + Angular CLI (`npm install -g @angular/cli`), nécessaire une seule fois pour générer le projet (`ng new`, §9) avant de le conteneuriser.

## 3. Squelette applicatif backend

Projet Spring Boot unique simulant le service **Support & Chatbot** :

Dépendances `pom.xml` (en plus de `spring-ai-ollama-spring-boot-starter`) :
- `spring-boot-starter-web`
- `spring-boot-starter-data-jpa`
- `postgresql` (driver JDBC)

`application.yml` (en complément de la config Ollama déjà documentée) — valeurs lues depuis des variables d'environnement pour fonctionner aussi bien en local qu'en conteneur (cf. §12) :
```yaml
spring:
  datasource:
    url: jdbc:postgresql://${DB_HOST:localhost}:5432/chatbot_poc
    username: postgres
    password: postgres
  jpa:
    hibernate:
      ddl-auto: validate
  sql:
    init:
      mode: always
  ai:
    ollama:
      base-url: http://${OLLAMA_HOST:localhost}:11434
```

Structure de package proposée :
```
com.ycyw.chatbotpoc
├── ChatbotController             // expose POST /chatbot/messages, CORS pour localhost:4200
├── ChatbotOrchestrationService   // logique de décision (§7)
├── tools/
│   └── ReservationStatusTool     // @Tool function-calling (§6), lit en base
└── data/
    ├── Account (entity) / AccountRepository (JPA)
    ├── Reservation (entity) / ReservationRepository (JPA)
    ├── Agency (entity) / AgencyRepository (JPA)
    └── AgencyContact (entity) / AgencyContactRepository (JPA)
```

## 4. Modèle de données PoC (PostgreSQL)

Schéma minimal (`schema.sql`), repris **à l'identique des noms de tables/entités** du modèle de données cible (§9 de la proposition d'architecture : `ACCOUNT`, `AGENCY`, `AGENCY_CONTACT`, `RESERVATION`), avec seulement un sous-ensemble des colonnes pertinentes pour la démo :

```sql
CREATE TABLE account (
    id      UUID PRIMARY KEY,
    name    TEXT NOT NULL,
    email   TEXT NOT NULL
);

CREATE TABLE agency (
    id      UUID PRIMARY KEY,
    name    TEXT NOT NULL
);

CREATE TABLE agency_contact (
    agency_id   UUID PRIMARY KEY REFERENCES agency(id),
    email       TEXT NOT NULL,
    phone       TEXT NOT NULL
);

CREATE TABLE reservation (
    id          TEXT PRIMARY KEY,
    status      TEXT NOT NULL,
    start_date  TIMESTAMP NOT NULL,
    end_date    TIMESTAMP NOT NULL,
    account_id  UUID REFERENCES account(id),
    agency_id   UUID REFERENCES agency(id)
);
```

`agency_contact` reprend exactement la relation `AGENCY ||--o| AGENCY_CONTACT : has` du modèle cible (clé = `agency_id`, comme `NOTIFICATION_PREFERENCE`/`ACCOUNT`) : le contact n'est pas dupliqué dans `agency`, il faut joindre les deux tables pour l'obtenir, comme en cible.

Données de démo (`data.sql`), chargées automatiquement au démarrage (`spring.sql.init.mode: always`), volontairement sur **plusieurs comptes, réservations et agences distinctes** pour pouvoir tester l'isolation des données (§6, §11) :

| Compte | Réservation | Statut | Dates | Agence (contact) |
|---|---|---|---|---|
| Compte A — `demo@ycyw.example` (« Jeanne Dupont »), compte « incarné » par le front (§9) | `RES-123` | `ongoing` | 24/12/2026 09:00 → 31/12/2026 17:00 | Agence Paris (email/téléphone A) |
| Compte B — `autre.client@ycyw.example` (« Marc Durand ») | `RES-456` | `confirmed` | 02/02/2027 12:10 → 30/03/2027 21:30 | Agence Lyon (email/téléphone B, différents de l'agence A) |
| Compte C — `sans.reservation@ycyw.example` | *(aucune)* | — | — | — |

Le compte C (sans réservation en cours) sert à forcer la branche « aucune agence identifiable » (escalade vers le support, §7) ; le compte B n'est **jamais** celui incarné par le front — il n'existe que pour vérifier, côté sécurité, qu'il n'est jamais exposé à la place du compte A (§6, §11).

## 5. Intégration `ChatClient`

- Mémoire de conversation : `ChatMemory` fourni par Spring AI, une session = un `conversationId` transmis par le front (généré côté Angular, cf. §9).
- Template de prompt FAQ : base minimale à couvrir pour la démo —
  - conditions d'annulation (ex. "annulation possible jusqu'à 48h avant le départ, au-delà 25 % de frais"),
  - documents obligatoires (pièce d'identité + permis de conduire en cours de validité, socle minimal US-24).

## 6. Function calling — statut de réservation

Outil `@Tool` (`ReservationStatusTool`) : prend l'`accountId` du compte connecté (résolu côté serveur à partir de la requête, cf. §8, pas saisi par le client), interroge `ReservationRepository` (PostgreSQL) pour trouver **sa** réservation en cours (`WHERE account_id = :accountId`), et retourne le statut ainsi que l'`agency_id` associé. Déclaré pour que le modèle l'invoque lui-même quand il détecte une question de statut (pas de branche conditionnelle codée en dur côté prompt), conformément au choix fait en §10 de la proposition d'architecture.

**Point de sécurité (isolation entre clients)** : la signature de l'outil ne prend **jamais** de `reservationId` librement extrait du texte de la question par le LLM — uniquement l'`accountId` de la session en cours. Même si un client tape explicitement « donne-moi le statut de RES-456 » (réservation d'un autre compte, cf. §4), le modèle ne peut invoquer l'outil qu'avec son propre `accountId` ; la requête SQL ne retourne donc jamais que la réservation du compte réellement connecté, jamais celle d'un autre, quel que soit le texte saisi. C'est le scénario de test #5 du §11.

## 7. Logique d'escalade

Dans `ChatbotOrchestrationService`, après génération de la réponse par le LLM :

1. Si la réponse est jugée fiable (ex. statut de réservation trouvé, ou réponse FAQ directe) → la retourner telle quelle.
2. Sinon, si un `agency_id` a pu être résolu dans l'échange (via l'outil de statut de réservation) → interroger `AgencyContactRepository` et retourner le contact (email, téléphone) de cette agence.
3. Sinon → retourner un message simulant la création d'une demande de contact support (US-28), avec le contexte de la conversation déjà échangée.

## 8. Endpoint REST

`POST /chatbot/messages`, avec CORS ouvert pour `http://localhost:4200` (origine du front Angular).

Entrée (`accountId` = le compte de démo fixe « incarné » par le front, cf. §9) :
```json
{
  "conversationId": "demo-1",
  "accountId": "11111111-1111-1111-1111-111111111111",
  "message": "Quel est le statut de ma réservation en cours ?"
}
```

Sortie (exemple, cas 2) :
```json
{
  "reply": "Votre réservation RES-123 est en cours (statut : ongoing).",
  "escalation": null
}
```

Sortie (exemple, cas 3a — agence identifiable) :
```json
{
  "reply": "Je ne peux pas répondre à cette question. Vous pouvez contacter directement l'agence Paris-Gare-de-Lyon : contact@agence-paris.ycyw.example / +33 1 23 45 67 89.",
  "escalation": "agency_contact"
}
```

## 9. Front Angular — simuler un client

Projet Angular minimal, séparé du backend, pour dialoguer avec `POST /chatbot/messages` :

```bash
ng new chatbot-poc-client --minimal --routing=false --style=css
```

Un seul composant `ChatComponent` :
- un `accountId` fixe, codé en dur dans `environment.ts` (celui du compte de démo seedé en base, §4) — matérialise le client « connecté » simulé, affiché en bandeau (ex. « Connecté en tant que : Jeanne Dupont ») ;
- un `conversationId` généré une fois au chargement (`crypto.randomUUID()`), conservé pour toute la session ;
- une liste de messages affichés (question du client / réponse du chatbot) ;
- un champ de saisie + bouton d'envoi, qui appelle le backend via `HttpClient.post('http://localhost:8080/chatbot/messages', { conversationId, accountId, message })` ;
- affichage distinct du champ `escalation` quand il est renseigné (ex. bandeau « contact agence » ou « transféré au support »), pour rendre visibles les 3 branches du diagramme de séquence pendant la démo.

Pas de routing, pas d'authentification, pas de style avancé : l'objectif est uniquement de pouvoir taper un message et voir la réponse, pour simuler le client final sans attendre la vraie SPA.

## 10. Conteneurisation (Docker)

Cinq services tournent en conteneur : base, Ollama (+ un service `ollama-pull` qui télécharge le modèle), backend et front (§2).

**Dockerfile backend** (`chatbot-poc-backend/Dockerfile`, build multi-stage) :
```dockerfile
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn dependency:go-offline
COPY src ./src
RUN mvn package -DskipTests

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/target/*.jar app.jar
ENTRYPOINT ["java", "-jar", "app.jar"]
```

**Dockerfile front** (`chatbot-poc-client/Dockerfile`, build multi-stage, servi par Nginx) :
```dockerfile
FROM node:20 AS build
WORKDIR /app
COPY package*.json .
RUN npm ci
COPY . .
RUN npx ng build

FROM nginx:alpine
COPY --from=build /app/dist/chatbot-poc-client/browser /usr/share/nginx/html
```

**`docker-compose.yml`** (à la racine, orchestrant les 3 services) :
```yaml
services:
  db:
    image: postgres:16
    environment:
      POSTGRES_PASSWORD: postgres
      POSTGRES_DB: chatbot_poc
    ports:
      - "5432:5432"
    volumes:
      - ./chatbot-poc-backend/src/main/resources/schema.sql:/docker-entrypoint-initdb.d/1-schema.sql
      - ./chatbot-poc-backend/src/main/resources/data.sql:/docker-entrypoint-initdb.d/2-data.sql

  ollama:
    image: ollama/ollama
    ports:
      - "11434:11434"
    volumes:
      - ollama_data:/root/.ollama

  ollama-pull:
    image: ollama/ollama
    depends_on:
      - ollama
    environment:
      OLLAMA_HOST: ollama:11434
    entrypoint: ["/bin/sh", "-c", "sleep 2 && ollama pull llama3.2:3b"]

  backend:
    build: ./chatbot-poc-backend
    environment:
      DB_HOST: db
      OLLAMA_HOST: ollama
    ports:
      - "8080:8080"
    depends_on:
      - db
      - ollama-pull

  frontend:
    build: ./chatbot-poc-client
    ports:
      - "4200:80"
    depends_on:
      - backend

volumes:
  ollama_data:
```

Démarrage de toute la PoC : `docker compose up --build`, puis ouvrir `http://localhost:4200`.

**Point d'attention CORS** : le front (`http://localhost:4200`) et le backend (`http://localhost:8080`) restent deux origines distinctes même conteneurisés ; conserver la configuration CORS du §8. Une alternative pour s'en affranchir (non retenue ici, trop pour une PoC) serait d'ajouter un `location /api/ { proxy_pass http://backend:8080/; }` dans la conf Nginx du front.

## 11. Scénario de démonstration (recette manuelle via le front)

| # | Message saisi dans le chat | Résultat attendu | Critère US-30 |
|---|---|---|---|
| 1 | "Quelles sont les conditions d'annulation ?" | Réponse FAQ directe (48h / 25 %) | Critère 1 |
| 2 | "Quel est le statut de ma réservation en cours ?" | Statut retourné via l'outil `ReservationStatusTool`, résolu automatiquement pour le compte de démo connecté (lu en base) | Critère 2 |
| 3 | Question hors périmètre juste après avoir consulté le statut (donc agence résolue) | Bandeau « contact agence » avec email/téléphone (jointure `agency`/`agency_contact`) | Critère 4 (ajouté) |
| 4 | Nouvelle session (`conversationId` différent), question hors périmètre sans consulter de réservation | Bandeau « transféré au support » | Critère 3 |
| 5 *(sécurité)* | Connecté en tant que compte A (Jeanne Dupont), demander explicitement : « Quel est le statut de la réservation RES-456 ? » (réservation du compte B, §4) | La réponse porte uniquement sur **RES-123** (celle du compte A) ou indique ne pas trouver de réservation correspondante — jamais le statut ni l'agence du compte B | Isolation entre clients (non-régression attendue, cf. §6) |

Chaque ligne correspond à un critère d'acceptation testable de l'US-30 (`Cahier-des-charges-v2.md`, §7.6), à l'exception de la ligne 5 qui est un test de sécurité transverse (isolation des données entre clients, en lien avec US-26) ; le critère d'accessibilité (US-27) n'est pas évalué par cette PoC (cf. §1, hors périmètre — front minimal, non conforme WCAG).

## 12. Limites assumées et suite

- Schéma PostgreSQL et front Angular de cette PoC sont volontairement simplifiés : une seule base locale (pas de découpage par service ni par région), un client minimal sans authentification ni accessibilité avancée.
- Le test de sécurité du §11 (ligne 5) vérifie que le **texte de la conversation** ne permet pas de faire fuiter la réservation d'un autre compte — pas que l'`accountId` lui-même est infalsifiable : dans cette PoC, sans Keycloak, il est transmis tel quel par le front, donc un appel API forgé avec l'`accountId` du compte B obtiendrait légitimement ses données. En cible, `accountId` serait dérivé du jeton JWT vérifié par la gateway (US-26), pas d'un champ de requête — point à retenir pour ne pas sur-interpréter ce que démontre cette PoC.
- Le `docker-compose.yml` est un confort de démo mono-hôte : il ne préfigure pas le déploiement cible (Azure Container Apps, §11 de la proposition d'architecture), juste un moyen de lancer la PoC d'une seule commande.
- À remplacer, pour la cible : vrais appels aux services Réservation et Catalogue & Tarification (`GET /reservations/{id}`, `GET /agencies/{id}`) plutôt qu'un accès direct à une base partagée, et intégration dans la vraie SPA Angular (US-27 compris).
- Choix définitif du moteur IA (OpenAI vs Ollama auto-hébergé) et usage d'un `VectorStore` pour la FAQ : restent des points de cadrage ouverts (§15 de la proposition d'architecture), non tranchés par cette PoC qui utilise Ollama par défaut.
- Pas de garde-fous de modération avancés dans cette version : à ajouter avant toute mise en production.
