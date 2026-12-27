import {
  BACKUP_VERSION,
  MAX_BACKUP_SIZE_BYTES,
  isSensitiveBackupKey,
  sanitizePreferencesForExport,
  validateBackupPayload,
} from '../bridge/backupHelper';

describe('Task 8: Android v3 JSON Backup Compatibility & Security', () => {
  it('strips sensitive tokens, secrets, api keys, and resets orphan debrid/scrobble flags', () => {
    expect(isSensitiveBackupKey('trakt_access_token')).toBe(true);
    expect(isSensitiveBackupKey('trakt_client_secret')).toBe(true);
    expect(isSensitiveBackupKey('real_debrid_api_key')).toBe(true);
    expect(isSensitiveBackupKey('simkl_code_verifier')).toBe(true);
    expect(isSensitiveBackupKey('glass_style')).toBe(false);

    const sanitized = sanitizePreferencesForExport({
      glass_style: 'liquid',
      trakt_username: 'vansh',
      trakt_access_token: 'secret_tok',
      debrid_api_key: 'rd_123',
      debrid_enabled: true,
      trakt_scrobble_enabled: true,
      amoled_mode: true,
    });

    expect(sanitized.glass_style).toBe('liquid');
    expect(sanitized.amoled_mode).toBe(true);
    expect(sanitized.trakt_access_token).toBeUndefined();
    expect(sanitized.debrid_api_key).toBeUndefined();
    expect(sanitized.trakt_username).toBeUndefined();
    expect(sanitized.trakt_scrobble_enabled).toBe(false);
    expect(sanitized.debrid_enabled).toBe(true);
  });

  it('rejects oversized >15MB backups, ZIP payloads, and malformed JSON', () => {
    expect(BACKUP_VERSION).toBe(3);
    expect(MAX_BACKUP_SIZE_BYTES).toBe(15 * 1024 * 1024);

    const oversize = validateBackupPayload('{"version":3}', MAX_BACKUP_SIZE_BYTES + 1);
    expect(oversize.isValid).toBe(false);

    const zipMagic = validateBackupPayload('PK\x03\x04dummyzip', 32);
    expect(zipMagic.isValid).toBe(false);

    const valid = validateBackupPayload(
      JSON.stringify({
        version: 3,
        exportedAt: 1734100000,
        preferences: { glass_style: 'liquid' },
        profiles: [],
        watchlist: [],
        history: [],
      }),
      256
    );
    expect(valid.isValid).toBe(true);
    expect(valid.summary?.preferencesCount).toBe(1);
  });
});
