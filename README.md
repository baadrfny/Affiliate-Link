
# AffiliateLink — Profile Module

## Présentation

Le module **Profile** constitue la première brique de la plateforme AffiliateLink, une plateforme d'affiliation qui met en relation des publishers et des advertisers.

Il permet de créer et de consulter les profils des utilisateurs. L'administrateur peut également valider, suspendre ou réactiver un compte avant que celui-ci puisse utiliser les fonctionnalités de la plateforme.

## Objectifs

- Gérer les profils des publishers et des advertisers.
- Garantir l'unicité des adresses email sur toute la plateforme.
- Gérer les statuts des comptes selon les règles métier.
- Exposer une API REST pour créer et consulter les profils.
- Organiser le code par domaine métier.
- Garantir la cohérence de la base de données avec Flyway et Hibernate.

## Technologies utilisées

- Java 17
- Spring Boot
- Spring Data JPA
- Hibernate
- PostgreSQL
- Flyway
- Bean Validation
- Maven
- Docker Compose
- JUnit 5
- Postman

## Fonctionnalités

### 1. Gestion des publishers

Un publisher peut créer un profil contenant les informations suivantes :

- Email
- Prénom
- Nom
- Niche
- Biographie
- Pays

Les niches autorisées sont :

`BEAUTY`, `TECH`, `GAMING`, `TRAVEL`, `LIFESTYLE`, `FOOD`, `SPORT`.

L'application permet également de consulter un publisher par son identifiant ou de récupérer la liste des publishers.

### 2. Gestion des advertisers

Un advertiser peut créer un compte contenant :

- Email
- Raison sociale
- Secteur d'activité
- Site web

L'application permet également de consulter un advertiser par son identifiant ou de récupérer la liste des advertisers.

### 3. Gestion des statuts

Chaque nouveau compte est créé avec le statut `PENDING`.

Les transitions autorisées sont les suivantes :

| Statut actuel | Nouveau statut autorisé |
|---|---|
| `PENDING` | `ACTIVE` |
| `ACTIVE` | `SUSPENDED` |
| `SUSPENDED` | `ACTIVE` |

L'administrateur peut valider un compte, suspendre un compte actif ou réactiver un compte suspendu.

Un compte n'est jamais supprimé : il peut être suspendu.

## Règles métier

- L'adresse email doit être unique sur toute la plateforme.
- Un même email ne peut pas être utilisé simultanément par un publisher et un advertiser.
- Tout nouveau compte possède le statut `PENDING`.
- Seules les transitions de statut définies dans le brief sont autorisées.
- Les règles métier liées aux transitions de statut sont gérées par les entités.
- Les erreurs métier sont traitées de manière centralisée.

## Modèle de données

### Profile

Classe abstraite commune aux différents types de profils.

Attributs :

- `id`
- `email`
- `status`
- `createdAt`

### Publisher

Hérite de `Profile`.

Attributs spécifiques :

- `firstName`
- `lastName`
- `niche`
- `bio`
- `country`

### Advertiser

Hérite de `Profile`.

Attributs spécifiques :

- `companyName`
- `sector`
- `website`

### Héritage JPA

L'héritage est implémenté avec la stratégie `JOINED`, qui utilise une table commune pour les attributs de `Profile` et une table spécifique pour chaque type de profil.

Exemples de tables :

- `profile_profiles`
- `profile_publishers`
- `profile_advertisers`

## API REST

| Méthode | Endpoint | Description | Réponses attendues |
|---|---|---|---|
| `POST` | `/api/publishers` | Créer un publisher | `201`, `400`, `409` |
| `GET` | `/api/publishers` | Lister les publishers | `200` |
| `GET` | `/api/publishers/{id}` | Consulter un publisher | `200`, `404` |
| `POST` | `/api/advertisers` | Créer un advertiser | `201`, `400`, `409` |
| `GET` | `/api/advertisers` | Lister les advertisers | `200` |
| `GET` | `/api/advertisers/{id}` | Consulter un advertiser | `200`, `404` |
| `PATCH` | `/api/admin/profiles/{id}/status` | Modifier le statut d'un profil | `204`, `404`, `409` |

## Architecture du code

Le projet suit une organisation **package-by-feature** afin de regrouper les composants liés au même domaine métier.

```text
com.affiliateLink
├── common
│   ├── exception
│   └── ...
└── profile
    ├── entity
    ├── repository
    ├── service
    ├── dto
    └── controller
```

Les responsabilités sont réparties comme suit :

- **Controller** : reçoit les requêtes HTTP et retourne les réponses.
- **Service** : orchestre les opérations métier.
- **Repository** : gère l'accès aux données.
- **Entity** : représente le modèle métier et porte les règles de gestion.
- **DTO** : définit les données acceptées et retournées par l'API.
- **Common** : contient les exceptions et les composants communs de gestion des erreurs.

Les dépendances sont injectées par constructeur.

## Validation et gestion des erreurs

Le module utilise Bean Validation pour contrôler les données entrantes, notamment avec `@Valid`, `@NotBlank` et `@Email`.

Les DTO d'entrée et de sortie sont définis sous forme de `record`. Les entités JPA ne sont pas exposées directement par l'API.

Un `@RestControllerAdvice` centralise la gestion des erreurs :

- `400 Bad Request` : données invalides.
- `404 Not Found` : profil introuvable.
- `409 Conflict` : email déjà utilisé ou transition de statut interdite.

## Base de données

PostgreSQL est lancé avec Docker Compose.

Flyway gère les migrations et la version du schéma de la base de données. Hibernate est configuré avec :

`spring.jpa.hibernate.ddl-auto=validate`

Cette configuration permet de vérifier la correspondance entre les entités JPA et le schéma créé par les migrations.

## Installation et lancement

### Prérequis

- Java 17
- Maven
- Docker Desktop
- Postman (pour tester l'API)

### Démarrer la base de données

À la racine du projet :

```bash
docker compose up -d
```

### Lancer l'application

```bash
mvn spring-boot:run
```

### Compiler et exécuter les tests

```bash
mvn clean verify
```

Vérifier la configuration de la connexion PostgreSQL dans `application.properties` ou `application.yml` avant le démarrage.

## Tests à effectuer

- Créer un publisher avec des données valides.
- Créer un advertiser avec des données valides.
- Vérifier l'unicité de l'email entre publishers et advertisers.
- Consulter un profil par son identifiant.
- Récupérer la liste des publishers et des advertisers.
- Vérifier la validation des données entrantes.
- Tester les transitions de statut autorisées et interdites.
- Vérifier les réponses HTTP et la gestion centralisée des erreurs.
- Vérifier la cohérence du schéma avec Flyway et Hibernate.

## Résultat attendu

Un module Profile fonctionnel, organisé par domaine, qui permet de gérer les comptes des publishers et des advertisers, de contrôler leurs statuts et d'exposer une API REST conforme aux exigences du brief.

## Authentication (AS-4, AS-5, AS-6)

Authentication is implemented with Spring Security, JWT access tokens and
persisted refresh tokens.

### Configuration

The JWT signing secret is **never committed**. It must be provided through the
`JWT_SECRET` environment variable. The value must be a Base64-encoded secret of at
least 256 bits (32 bytes).

```bash
# PowerShell
$env:JWT_SECRET="<base64-encoded-256-bit-secret>"

# Bash
export JWT_SECRET="<base64-encoded-256-bit-secret>"
```

Token lifetimes are configured in `application.yml`:

| Token | Property | Default |
|---|---|---|
| Access token | `jwt.access-token-expiration` | 15 minutes (`900000` ms) |
| Refresh token | `jwt.refresh-token-expiration` | 7 days (`604800000` ms) |

Tests use a separate dummy secret in `src/test/resources/application.properties`.

### Endpoints

| Method | Endpoint | Access | Description |
|---|---|---|---|
| `POST` | `/api/auth/login` | Public | Authenticate and receive access + refresh tokens |
| `POST` | `/api/auth/refresh` | Public | Rotate a valid refresh token and receive new tokens |
| `POST` | `/api/auth/logout` | Bearer access token | Revoke the authenticated user's refresh token |
| `POST` | `/api/publishers` | Public | Publisher registration |
| `POST` | `/api/advertisers` | Public | Advertiser registration |
| All other endpoints | - | Bearer access token | Protected |

### Login

```http
POST /api/auth/login
Content-Type: application/json

{
  "email": "user@example.com",
  "password": "Password123"
}
```

Successful response (`200 OK`):

```json
{
  "accessToken": "<jwt>",
  "refreshToken": "<jwt>",
  "tokenType": "Bearer",
  "expiresIn": 900
}
```

Invalid credentials, inactive (`PENDING`/`SUSPENDED`) accounts and legacy accounts
without a password are rejected with `401 Unauthorized` using the same
`ApiResponse` error format as the other endpoints.

### Protected endpoints and JWT filter

Every endpoint other than registration and login requires an access token:

```http
GET /api/publishers
Authorization: Bearer <access-token>
```

`JwtAuthenticationFilter` runs once per request, validates the token signature and
expiration, loads the current account from the database and fills the
`SecurityContextHolder`. Because the account is reloaded on every request, a
suspended account cannot keep using a token that was issued before the suspension.
Refresh tokens are rejected by the filter and cannot be used as access tokens.

Sessions are stateless; HTTP Basic, form login and the framework's built-in logout
are disabled. Application logout is handled by `POST /api/auth/logout`. Missing,
invalid or expired tokens receive `401 Unauthorized` from
`JwtAuthenticationEntryPoint`, using the usual `ApiResponse` format.

### Refresh token

```http
POST /api/auth/refresh
Content-Type: application/json

{
  "refreshToken": "<refresh-token>"
}
```

Successful response (`200 OK`):

```json
{
  "accessToken": "<new-jwt>",
  "refreshToken": "<new-refresh-jwt>",
  "tokenType": "Bearer",
  "expiresIn": 900
}
```

Persistence and revocation strategy:

- The refresh token is a signed JWT with `type=refresh` and a unique `jti`.
- Only a SHA-256 hash is stored in `profile_refresh_tokens`; the raw token is never
  stored or logged.
- The database row also stores the profile id, expiration date and a `revoked` flag.
- Each successful refresh **rotates** the token: the old row is marked as revoked and
  a new refresh token is persisted.
- Expired, revoked, unknown or non-refresh JWTs are rejected with
  `401 Unauthorized`.
- Refresh is refused if the account is no longer `ACTIVE`.
- Migration: `V6__create_refresh_tokens_table.sql`.

### Logout

```http
POST /api/auth/logout
Authorization: Bearer <access-token>
Content-Type: application/json

{
  "refreshToken": "<refresh-token>"
}
```

The endpoint requires a valid access token. The authenticated email is read from the
security context and used to load the profile; the profile id is never taken from the
client. The supplied refresh token is validated with the same rules as refresh
(valid signature, `type=refresh`, known, not expired, not revoked) and must belong to
the authenticated profile. Only then is it revoked.

Successful logout returns `204 No Content`. Invalid, expired, revoked, unknown or
non-refresh tokens, and tokens owned by another profile, return `401 Unauthorized`.

Revoking a refresh token does **not** invalidate an already issued access token; the
access token remains valid until it expires.

### Frontend automatic token renewal workflow

1. After login, keep the access token and refresh token in memory or in secure
   storage. Never log them.
2. Send `Authorization: Bearer <access-token>` on protected requests.
3. When a protected request returns `401` because the access token expired, call
   `POST /api/auth/refresh` once with the stored refresh token.
4. Replace **both** stored tokens with the new values returned by the refresh
   endpoint, because the old refresh token is revoked by rotation.
5. Retry the original request once with the new access token.
6. If refresh fails (`401`), clear both tokens and send the user back to the login
   page.
7. If several requests fail at the same time, share one refresh request instead of
   sending many in parallel, to avoid using the same rotated token twice.

### Manual testing with Postman

Import `postman/AffiliateLink-Auth.postman_collection.json`. It contains registration,
login, refresh and a protected request. The login and refresh requests store the two
tokens in collection variables.

New accounts are created with the `PENDING` status, so login is refused until an
administrator activates the account. For local testing, activate it directly in
PostgreSQL:

```sql
UPDATE profile_profiles
SET status = 'ACTIVE'
WHERE email = 'publisher@example.com';
```

The application must be started with `JWT_SECRET` set, as described above.

### References

- Spring Security reference: <https://docs.spring.io/spring-security/reference/>
- Spring Security authentication: <https://docs.spring.io/spring-security/reference/servlet/authentication/index.html>
- JJWT documentation: <https://github.com/jwtk/jjwt>
- JJWT signing keys: <https://github.com/jwtk/jjwt#signing-keys>
