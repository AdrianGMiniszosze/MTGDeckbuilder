/// <reference types="vite/client" />

interface ImportMetaEnv {
  /** Absolute or relative base URL of the Spring Boot API. */
  readonly VITE_API_BASE_URL?: string;
}

interface ImportMeta {
  readonly env: ImportMetaEnv;
}
