import type { ReactNode } from 'react';
import type { ApiError } from '../api/http';
import ErrorBanner from './ErrorBanner';

/** A REST error with its list of problems (e.g. validation errors with locations). */
export default function ApiErrorBanner({ error, children }: { error: ApiError; children?: ReactNode }) {
  return (
    <ErrorBanner>
      <p className="font-semibold">{error.message}</p>
      {error.errors.length > 0 && (
        <ul className="mt-2 list-disc space-y-0.5 pl-5">
          {error.errors.map((e, i) => (
            <li key={i}>{e}</li>
          ))}
        </ul>
      )}
      {children}
    </ErrorBanner>
  );
}
