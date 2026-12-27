import { useEffect, useState } from 'react';
import { ByngeModal, PrimaryButton, SecondaryButton } from './GlassPrimitives';

interface PinLockoutState {
  failedAttempts: number;
  cooldownUntil: number;
}

const memoryLockoutMap = new Map<string, PinLockoutState>();
const STORAGE_PREFIX = 'bynge_pin_lockout:';

function readLockout(key: string): PinLockoutState {
  try {
    if (typeof sessionStorage !== 'undefined') {
      const raw = sessionStorage.getItem(`${STORAGE_PREFIX}${key}`);
      if (raw) {
        const parsed = JSON.parse(raw) as Partial<PinLockoutState>;
        if (
          typeof parsed.failedAttempts === 'number' &&
          typeof parsed.cooldownUntil === 'number'
        ) {
          return {
            failedAttempts: parsed.failedAttempts,
            cooldownUntil: parsed.cooldownUntil,
          };
        }
      }
      return { failedAttempts: 0, cooldownUntil: 0 };
    }
  } catch {
    // fall through to in-memory map
  }
  return memoryLockoutMap.get(key) ?? { failedAttempts: 0, cooldownUntil: 0 };
}

function writeLockout(key: string, state: PinLockoutState): void {
  memoryLockoutMap.set(key, state);
  try {
    if (typeof sessionStorage !== 'undefined') {
      if (state.failedAttempts === 0 && state.cooldownUntil === 0) {
        sessionStorage.removeItem(`${STORAGE_PREFIX}${key}`);
      } else {
        sessionStorage.setItem(`${STORAGE_PREFIX}${key}`, JSON.stringify(state));
      }
    }
  } catch {
    // ignore storage errors
  }
}

export function ProfilePinModal({
  open,
  profileId,
  profileName,
  allowCancel = true,
  onSwitchProfile,
  onClose,
  onVerify,
  onSuccess,
}: {
  open: boolean;
  profileId?: string;
  profileName: string;
  allowCancel?: boolean;
  onSwitchProfile?: () => void;
  onClose: () => void;
  onVerify: (pin: string) => Promise<boolean>;
  onSuccess: () => void;
}) {
  const lockoutKey = profileId ?? profileName;
  const [pin, setPin] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [checking, setChecking] = useState(false);
  const [failedAttempts, setFailedAttempts] = useState(() => readLockout(lockoutKey).failedAttempts);
  const [cooldownUntil, setCooldownUntil] = useState(() => readLockout(lockoutKey).cooldownUntil);

  useEffect(() => {
    if (!open) {
      setPin('');
      setError(null);
      setChecking(false);
      return;
    }
    const persisted = readLockout(lockoutKey);
    setFailedAttempts(persisted.failedAttempts);
    setCooldownUntil(persisted.cooldownUntil);
  }, [open, lockoutKey]);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    const persisted = readLockout(lockoutKey);
    const activeCooldown = Math.max(cooldownUntil, persisted.cooldownUntil);
    if (Date.now() < activeCooldown) {
      setCooldownUntil(activeCooldown);
      const rem = Math.ceil((activeCooldown - Date.now()) / 1000);
      setError(`Too many attempts. Wait ${rem}s before retrying.`);
      return;
    }
    setChecking(true);
    setError(null);
    try {
      const ok = await onVerify(pin);
      if (ok) {
        setPin('');
        setFailedAttempts(0);
        setCooldownUntil(0);
        writeLockout(lockoutKey, { failedAttempts: 0, cooldownUntil: 0 });
        onSuccess();
      } else {
        const nextFails = Math.max(failedAttempts, persisted.failedAttempts) + 1;
        setFailedAttempts(nextFails);
        if (nextFails >= 5) {
          const nextCooldown = Date.now() + 30_000;
          setCooldownUntil(nextCooldown);
          writeLockout(lockoutKey, { failedAttempts: nextFails, cooldownUntil: nextCooldown });
          setError('Too many failed PIN attempts. Locked for 30s.');
        } else {
          writeLockout(lockoutKey, { failedAttempts: nextFails, cooldownUntil: 0 });
          setError('Incorrect PIN. Please try again.');
        }
      }
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Unable to verify PIN');
    } finally {
      setChecking(false);
    }
  };

  return (
    <ByngeModal
      open={open}
      title={`Unlock ${profileName}`}
      onClose={allowCancel ? onClose : () => {}}
      maxWidthClass="max-w-[360px]"
    >
      <form onSubmit={handleSubmit} className="space-y-4">
        <input
          type="password"
          inputMode="numeric"
          maxLength={6}
          placeholder="4–6 digit PIN"
          value={pin}
          onChange={(e) => setPin(e.target.value.replace(/\D/g, ''))}
          className="w-full px-4 h-11 rounded-[14px] bg-black/40 border border-white/12 text-center tracking-[0.4em] text-base text-white focus:outline-none focus:border-[var(--accent-primary)]"
          autoFocus
        />
        {error && <div className="text-xs text-[#FF453A]">{error}</div>}
        <div className="flex items-center justify-between gap-2">
          {onSwitchProfile ? (
            <SecondaryButton type="button" onClick={onSwitchProfile}>
              Switch Profile
            </SecondaryButton>
          ) : (
            <span />
          )}
          <div className="flex items-center gap-2">
            {allowCancel && (
              <SecondaryButton type="button" onClick={onClose}>
                Cancel
              </SecondaryButton>
            )}
            <PrimaryButton type="submit" disabled={checking || pin.trim().length < 4}>
              {checking ? 'Checking...' : 'Unlock'}
            </PrimaryButton>
          </div>
        </div>
      </form>
    </ByngeModal>
  );
}
