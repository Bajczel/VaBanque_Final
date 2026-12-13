import { useCallback, useEffect, useState } from 'react';
import { type CategoryDetails, searchCategories } from '../../api/categories';
import { ApiError } from '../../api/http';

const DEBOUNCE_MS = 250;

/** Searches the category library as the user types (debounced; stale responses are dropped). */
export function useCategorySearch(query: string) {
  const [results, setResults] = useState<CategoryDetails[] | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<ApiError | null>(null);
  const [reloadCount, setReloadCount] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    setLoading(true);
    const timer = setTimeout(() => {
      searchCategories(query, controller.signal)
        .then((list) => {
          setResults(list);
          setError(null);
        })
        .catch((e: ApiError) => {
          if (!controller.signal.aborted) setError(e);
        })
        .finally(() => {
          if (!controller.signal.aborted) setLoading(false);
        });
    }, DEBOUNCE_MS);
    return () => {
      clearTimeout(timer);
      controller.abort();
    };
  }, [query, reloadCount]);

  const reload = useCallback(() => setReloadCount((n) => n + 1), []);
  return { results, loading, error, reload };
}
