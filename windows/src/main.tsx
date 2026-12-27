import React from 'react';
import ReactDOM from 'react-dom/client';
import { getCurrentWindow } from '@tauri-apps/api/window';
import './styles/tokens.css';
import './styles/glass.css';
import { App } from './App';
import { isTauriRuntime } from './bridge/tauriBridge';

ReactDOM.createRoot(document.getElementById('root')!).render(
  <React.StrictMode>
    <App />
  </React.StrictMode>
);

if (isTauriRuntime()) {
  try {
    void getCurrentWindow().show();
  } catch {
    // ignore outside Tauri webview
  }
}
