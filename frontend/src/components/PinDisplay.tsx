import { useState } from 'react';

export default function PinDisplay({ pin }: { pin: string }) {
  const [copied, setCopied] = useState(false);

  const copy = async () => {
    try {
      await navigator.clipboard.writeText(pin);
      setCopied(true);
      setTimeout(() => setCopied(false), 1500);
    } catch {
      // Clipboard unavailable (insecure context): the PIN is visible anyway.
    }
  };

  return (
    <div className="text-center">
      <p className="text-sm font-medium uppercase tracking-wider text-slate-500">Kod PIN gry</p>
      <button
        type="button"
        onClick={copy}
        className="mt-2 rounded-xl px-4 font-mono text-6xl font-bold tracking-[0.15em] text-slate-900 hover:bg-slate-100 sm:text-7xl"
        title="Kliknij, aby skopiować"
      >
        {pin.slice(0, 3)}&nbsp;{pin.slice(3)}
      </button>
      <p className="mt-2 h-5 text-xs text-slate-500">{copied ? 'Skopiowano!' : `Wejdź na ${location.host} i wpisz kod`}</p>
    </div>
  );
}
