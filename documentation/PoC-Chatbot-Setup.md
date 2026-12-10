# Mise en place de la PoC du chatbot (Spring AI + Ollama)

Ce document décrit les étapes pour configurer le moteur LLM de la PoC du chatbot, sans dépendance cloud ni coût (Ollama), ainsi que son branchement côté Spring AI.

## 1. Installer Ollama

Deux options :

### Option A — via docker-compose (recommandé)

Aucune installation : `docker-compose.yaml` (racine du repo) déclare un service `ollama` (image `ollama/ollama`) et un service `ollama-pull` qui télécharge automatiquement le modèle `llama3.2:3b` au premier démarrage. `docker compose up --build` suffit — voir §10/§12 de `PoC-Chatbot-Plan.md`. Le modèle téléchargé est conservé dans un volume Docker (`ollama_data`), donc les démarrages suivants n'ont plus besoin de le re-télécharger.

### Option B — Ollama installé en local (sans Docker)

- Télécharger l'installeur depuis [ollama.com/download](https://ollama.com/download) et l'exécuter.
- Ou, via le gestionnaire de paquets Windows :

```powershell
winget install --id Ollama.Ollama
```

Puis télécharger le modèle :

```bash
ollama pull llama3.2:3b
```

Ce modèle (environ 2 Go) offre un bon compromis taille/qualité pour une démo : suffisant pour répondre à des questions de FAQ et exécuter du function calling (consultation du statut d'une réservation).

Alternative plus qualitative mais plus lourde : `llama3` (8B, environ 4,7 Go), à réserver si la connexion le permet et si la qualité des réponses du 3B est jugée insuffisante.

## 2. Vérifier que le service tourne

```bash
ollama list
```

- **Option A (docker-compose)** : `docker exec -it <container_ollama> ollama list` doit afficher `llama3.2:3b` une fois le service `ollama-pull` terminé (voir ses logs).
- **Option B (local)** : sur Windows, Ollama est généralement lancé automatiquement comme service après l'installation et écoute par défaut sur `http://localhost:11434`. La commande `ollama list` doit afficher `llama3.2:3b` sans erreur de connexion. Si besoin, démarrer le service manuellement :

```bash
ollama serve
```

## 3. Configuration côté Spring Boot

Dans le `pom.xml` du backend, utiliser le starter Ollama de Spring AI (au lieu du starter OpenAI) :

```xml
<dependency>
    <groupId>org.springframework.ai</groupId>
    <artifactId>spring-ai-ollama-spring-boot-starter</artifactId>
</dependency>
```

Dans `application.yml` :

```yaml
spring:
  ai:
    ollama:
      base-url: http://localhost:11434
      chat:
        options:
          model: llama3.2:3b
```

Aucune clé API, aucun compte, aucune facturation. Le reste du code applicatif (`ChatClient`, le contrôleur REST, le `@Tool` de recherche de réservation) reste strictement identique, grâce à l'abstraction fournie par Spring AI entre les différents fournisseurs de modèles.

## 4. Bascule future vers OpenAI (si besoin)

Pour revenir à OpenAI en production (ou comparer les réponses), il suffit de :

1. Remplacer le starter Maven (`spring-ai-ollama-spring-boot-starter` → `spring-ai-openai-spring-boot-starter`).
2. Remplacer le bloc `spring.ai.ollama` par `spring.ai.openai.api-key` (clé obtenue sur [platform.openai.com](https://platform.openai.com), facturée à l'usage).
3. Le code Java (`ChatClient`, fonctions, mémoire de conversation) ne change pas.
