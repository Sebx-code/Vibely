# Architecture cible de Vibely

Your campus. Your people. Your vibe.

~~~mermaid
flowchart LR
 M[Android et iOS • Compose] --> A[Supabase Auth]
 N[Next.js SSR] --> A
 M -->|Bearer| K[Ktor]
 N -->|Bearer| K
 K -->|validation| A
 K --> S[Services métier]
 S --> R[Repositories transactionnels]
 R --> P[(PostgreSQL)]
 R --> B[Storage privé]
 P -->|RLS par membre| T[Realtime]
 T --> M
~~~

Ktor contrôle les droits métier, limites et traitements JPEG. PostgreSQL conserve les relations, contraintes et transactions. L'identité vient de auth.users, jamais du corps HTTP. Les rôles administratifs et les clés de migration restent privés. Pas de fonction Edge ni de service de transcodage à financer pour le premier lot. Les fichiers restent dans Storage. Les clients n'obtiennent pas de clé privilégiée. L'écoute cible une conversation visible, sans abonnement global.

Les contrats sérialisés partagés restent dans core. L'ancien système est documenté dans [l'archive](ARCHITECTURE_FIREBASE.md). Les packages Kotlin et identifiants des applications restent stables. Le basculement est explicite et local. Voir [avancement et limites réelles](PROGRESS.md).

Références consultées le 13 décembre 2026 • [KMP et compatibilité Xcode/Android](https://kotlinlang.org/docs/multiplatform-compatibility-guide.html), [client Kotlin Supabase](https://supabase.com/docs/reference/kotlin/introduction), [JWT](https://supabase.com/docs/guides/auth/jwts), [RLS](https://supabase.com/docs/guides/database/postgres/row-level-security), [Realtime](https://supabase.com/docs/guides/realtime/postgres-changes), [historique des changements](https://supabase.com/changelog.md).
