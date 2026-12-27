export const BACKUP_VERSION = 3;
export const MAX_BACKUP_SIZE_BYTES = 15 * 1024 * 1024;

export interface BackupSummary {
  exportedAt: number;
  preferencesCount: number;
  profilesCount: number;
  addonsCount: number;
  playlistsCount: number;
  savedContentCount: number;
  historyCount: number;
}

export interface BackupInspectionResult {
  isValid: boolean;
  summary?: BackupSummary;
  errorMessage?: string;
}

export function isSensitiveBackupKey(key: string): boolean {
  const lower = key.toLowerCase();
  return (
    lower.includes('token') ||
    lower.includes('secret') ||
    lower.includes('api_key') ||
    lower.includes('apikey') ||
    lower.includes('code_verifier') ||
    lower.includes('codeverifier') ||
    lower.includes('password')
  );
}

export function sanitizePreferencesForExport(
  rawPrefs: Record<string, unknown>
): Record<string, unknown> {
  const out: Record<string, unknown> = {};
  const hasDebridKey = Object.keys(rawPrefs).some((k) => {
    const l = k.toLowerCase();
    return (
      (l.includes('debrid_api_key') || l.includes('debridapikey')) &&
      String(rawPrefs[k] ?? '').trim().length > 0
    );
  });

  for (const [key, val] of Object.entries(rawPrefs)) {
    if (isSensitiveBackupKey(key)) continue;
    if (key === 'trakt_username' || key === 'traktUsername') continue;
    if (key === 'trakt_scrobble_enabled' || key === 'traktScrobbleEnabled') {
      out[key] = false;
      continue;
    }
    if (key === 'debrid_enabled' || key === 'debridEnabled') {
      out[key] = hasDebridKey ? Boolean(val) : false;
      continue;
    }
    out[key] = val;
  }
  return out;
}

export function validateBackupPayload(rawText: string, byteLength: number): BackupInspectionResult {
  if (byteLength > MAX_BACKUP_SIZE_BYTES) {
    return { isValid: false, errorMessage: 'Backup file exceeds 15 MB limit' };
  }
  if (rawText.startsWith('PK\x03\x04') || !rawText.trim().startsWith('{')) {
    return { isValid: false, errorMessage: 'Invalid JSON syntax (ZIP/binary backups are unsupported)' };
  }
  try {
    const parsed = JSON.parse(rawText) as unknown;
    if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)) {
      return { isValid: false, errorMessage: 'Backup root must be a JSON object' };
    }
    const obj = parsed as Record<string, unknown>;
    const prefs = (obj.preferences as Record<string, unknown>) ?? {};
    const profiles = Array.isArray(obj.profiles) ? obj.profiles : [];
    const addons = Array.isArray(obj.addons) ? obj.addons : [];
    const playlists = Array.isArray(obj.playlists) ? obj.playlists : [];
    const watchlist = Array.isArray(obj.savedContent)
      ? obj.savedContent
      : Array.isArray(obj.watchlist)
        ? obj.watchlist
        : [];
    const history = Array.isArray(obj.playbackHistory)
      ? obj.playbackHistory
      : Array.isArray(obj.history)
        ? obj.history
        : [];

    return {
      isValid: true,
      summary: {
        exportedAt: Number(obj.exportedAt ?? 0),
        preferencesCount: Object.keys(prefs).length,
        profilesCount: profiles.length,
        addonsCount: addons.length,
        playlistsCount: playlists.length,
        savedContentCount: watchlist.length,
        historyCount: history.length,
      },
    };
  } catch (err) {
    return {
      isValid: false,
      errorMessage: err instanceof Error ? err.message : 'Invalid JSON backup',
    };
  }
}
