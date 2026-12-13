import type { FeedItem } from '../room/useEventFeed';

const TONES: Record<FeedItem['tone'], string> = {
  good: 'bg-emerald-600',
  bad: 'bg-rose-600',
  info: 'bg-slate-800',
};

export default function EventToast({ item }: { item: FeedItem | null }) {
  return (
    <div aria-live="polite" className="pointer-events-none fixed inset-x-0 bottom-6 z-10 flex justify-center px-4">
      {item && (
        <div key={item.id} className={`rounded-full px-5 py-2.5 text-sm font-semibold text-white shadow-lg ${TONES[item.tone]}`}>
          {item.text}
        </div>
      )}
    </div>
  );
}
