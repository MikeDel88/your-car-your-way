# Fonctionnement du chatbot (PoC US-30)

Ce document décrit le trajet réel d'une requête `POST /chatbot/messages`, de l'appel HTTP jusqu'à la réponse ou l'escalade. Il complète `PoC-Chatbot-Plan.md` (conception) et `PoC-Chatbot-Setup.md` (installation) en documentant l'implémentation telle qu'elle existe aujourd'hui dans `back/`.

Pas encore de front Angular à ce stade : le « client » est pour l'instant `curl` / Postman.

## 1. Séquence d'une requête

```mermaid
sequenceDiagram
    participant C as Client (curl)
    participant O as Orchestration<br/>(Controller → OrchestrationService)
    participant A as ChatClient (Spring AI)<br/>SessionMemoryAdvisor + ToolCallingAdvisor
    participant M as Ollama<br/>llama3.2:3b
    participant P as PostgreSQL

    C->>O: 1. POST /chatbot/messages
    O->>A: 2. .prompt().tools(reservationTool)
    A->>P: 3. lit l'historique (ai_session_event)
    A->>M: 4. prompt + historique + schéma d'outil

    rect rgba(185, 119, 14, 0.08)
    note over A,P: boucle d'appel d'outil — seulement si le modèle la juge nécessaire
    M->>A: 5. appelle getCurrentReservationStatus()
    A->>P: 6. ... WHERE account_id = :accountId (fixé serveur)
    P->>A: 7. statut + agencyId
    A->>M: 8. résultat injecté dans le contexte
    end

    M->>A: 9. réponse texte finale
    A->>P: 10. persiste le tour (ai_session_event)
    A->>O: 11. texte de réponse
    O->>C: 12. { reply, escalation }
```

**Étape 6, le point de sécurité** : le filtre `WHERE account_id = :accountId` garantit qu'un client ne voit jamais la réservation d'un autre compte. Cet `accountId` est fixé **par le serveur**, à la construction de `ReservationStatusTool`, jamais extrait du texte envoyé par le modèle — même si le client écrit explicitement « donne-moi le statut de RES-456 ». C'est une garantie structurelle, indépendante de ce que le LLM décide de faire.

## 2. La décision d'escalade (entre les étapes 11 et 12)

Prise dans `ChatbotOrchestrationService.handle()`, selon le contenu de la réponse du modèle :

| `escalation` | Condition | Résultat |
|---|---|---|
| `null` | La réponse n'est pas le sentinel `NON_RESOLU` | FAQ traitée directement, ou statut de réservation retrouvé via l'outil |
| `"agency_contact"` | `NON_RESOLU`, **et** une réservation a déjà été consultée dans l'échange (`agencyId` résolu par l'outil) | Email + téléphone de l'agence (table `agency_contact`) |
| `"support_transfer"` | `NON_RESOLU`, **et** aucune agence identifiable | Message de prise en charge simulée (US-28), sans perte du contexte déjà échangé |

## 3. Limite observée

> Avec `llama3.2:3b` (3 milliards de paramètres, exécuté localement), cette dernière décision n'est **pas fiable à 100 %** : le modèle suit parfois mal la consigne `NON_RESOLU`, ou invoque l'outil de statut sans qu'on le lui demande. Seule l'étape 6 (filtre SQL par `accountId`) est une garantie structurelle, indépendante de tout texte généré par le modèle.

## 4. Pile technique

- Spring Boot 4.2
- Spring AI 2.1 (`spring-ai-starter-model-session-jdbc` pour la mémoire conversationnelle)
- Ollama — modèle `llama3.2:3b`
- PostgreSQL 16

## 5. Fichiers clés

| Fichier | Rôle |
|---|---|
| `ChatbotController` | Expose `POST /chatbot/messages`, validation (`@Valid`), CORS |
| `ChatbotOrchestrationService` | Appelle le `ChatClient`, applique la logique d'escalade (§2) |
| `ReservationStatusTool` | Outil `@Tool` sans paramètre exposé au LLM ; `accountId` figé côté serveur |
| `ChatbotAiConfig` | Bean `ChatClient` ; charge le system prompt depuis `prompts/chatbot-system-prompt.md` |
| `prompts/chatbot-system-prompt.md` | FAQ (annulation, modification, documents), instruction du sentinel `NON_RESOLU` |
