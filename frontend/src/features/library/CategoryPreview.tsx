import type { CategoryDocument } from '../../api/categories';

/** The category's questions with answers (read-only), easiest first. */
export default function CategoryPreview({ category }: { category: CategoryDocument }) {
  return (
    <ol className="space-y-1.5 text-sm">
      {category.questions.map((q, i) => (
        <li key={i} className="flex gap-2">
          <span className="w-4 shrink-0 text-right text-xs leading-5 font-semibold text-slate-400">{i + 1}.</span>
          <div className="min-w-0">
            <p className="text-slate-700">{q.prompt}</p>
            <p className="text-xs text-emerald-700">
              → {q.answer}
              {q.alternatives.length > 0 && <span className="text-slate-400"> (też: {q.alternatives.join(', ')})</span>}
            </p>
          </div>
        </li>
      ))}
    </ol>
  );
}
