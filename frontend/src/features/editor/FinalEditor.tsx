import { ALTERNATIVES_SEPARATOR, type DraftFinal } from './draft';

const input =
  'block w-full rounded-md border-0 px-3 py-2 text-sm ring-1 ring-slate-300 placeholder:text-slate-400 focus:ring-2 focus:ring-indigo-600 focus:outline-none';

export default function FinalEditor({ final, onChange }: { final: DraftFinal; onChange: (f: DraftFinal) => void }) {
  const set = (patch: Partial<DraftFinal>) => onChange({ ...final, ...patch });

  return (
    <section className="max-w-2xl space-y-4 rounded-xl bg-white p-5 shadow-sm ring-1 ring-slate-200">
      <p className="text-sm text-slate-500">
        W finale grają gracze z dodatnim wynikiem. Najpierw widzą tylko kategorię i obstawiają, potem dostają pytanie.
      </p>
      <label className="block space-y-1">
        <span className="text-sm font-medium text-slate-700">Kategoria</span>
        <input value={final.category} onChange={(e) => set({ category: e.target.value })} maxLength={80} className={input} />
      </label>
      <label className="block space-y-1">
        <span className="text-sm font-medium text-slate-700">Pytanie</span>
        <textarea
          value={final.prompt}
          onChange={(e) => set({ prompt: e.target.value })}
          maxLength={500}
          rows={3}
          className={`${input} resize-y`}
        />
      </label>
      <div className="grid gap-4 sm:grid-cols-2">
        <label className="block space-y-1">
          <span className="text-sm font-medium text-slate-700">Odpowiedź</span>
          <input value={final.answer} onChange={(e) => set({ answer: e.target.value })} maxLength={200} className={input} />
        </label>
        <label className="block space-y-1">
          <span className="text-sm font-medium text-slate-700">Inne poprawne (oddziel {ALTERNATIVES_SEPARATOR})</span>
          <input value={final.alternatives} onChange={(e) => set({ alternatives: e.target.value })} className={input} />
        </label>
      </div>
    </section>
  );
}
