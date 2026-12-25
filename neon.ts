// Neon configuration for nqiya-app.
// Postgres is provided by Neon and injected through environment variables:
//   DB_URL                  pooled connection (application traffic, JDBC format)
//   SPRING_FLYWAY_URL       direct connection (Flyway migrations, JDBC format)
//   DB_USERNAME / DB_PASSWORD, SPRING_FLYWAY_USER / SPRING_FLYWAY_PASSWORD
// See .env.example for the full list. Never commit real connection strings.
export default {} as const;
