/// <reference types="vite/client" />

interface ImportMetaEnv {
  /** STOMP/SockJS endpoint; defaults to the same-origin `/ws-game` (proxied by Vite in dev). */
  readonly VITE_WS_URL?: string;
}

interface ImportMeta {
  readonly env: ImportMetaEnv;
}
