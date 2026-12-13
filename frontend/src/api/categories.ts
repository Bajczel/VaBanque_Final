import { copyTitle } from './boards';
import { downloadJson } from './download';
import { apiFetch } from './http';

/** A library category (backend CategoryDocument). Questions are easiest first and have no points. */
export interface CategoryDocument {
  title: string;
  description: string | null;
  questions: LibraryQuestion[];
}

export interface LibraryQuestion {
  prompt: string;
  answer: string;
  mediaUrl: string | null;
  alternatives: string[];
}

export interface CategoryDetails {
  id: string;
  /** Send back with the next update (detects edits from another window). */
  version: number;
  updatedAt: string;
  /** The owner's username (null for a category from before host accounts). */
  ownerName: string | null;
  /** Whether the logged-in host owns the category: only then it can be edited or deleted. */
  mine: boolean;
  category: CategoryDocument;
}

/** Title or description contains `query` (case-insensitive); empty query = newest categories. Max 100 results. */
export const searchCategories = (query: string, signal?: AbortSignal) =>
  apiFetch<CategoryDetails[]>(`/api/categories?q=${encodeURIComponent(query.trim())}`, { signal });

export const getCategory = (id: string) => apiFetch<CategoryDetails>(`/api/categories/${id}`);

export const createCategory = (category: CategoryDocument) =>
  apiFetch<CategoryDetails>('/api/categories', { method: 'POST', body: JSON.stringify(category) });

export const updateCategory = (id: string, version: number, category: CategoryDocument) =>
  apiFetch<CategoryDetails>(`/api/categories/${id}`, { method: 'PUT', body: JSON.stringify({ version, category }) });

export const deleteCategory = (id: string) => apiFetch<void>(`/api/categories/${id}`, { method: 'DELETE' });

/** Saves a copy of another host's category as the logged-in host's own category. */
export const copyCategory = (category: CategoryDocument) =>
  createCategory({ ...category, title: copyTitle(category.title, 80) });

export const downloadCategory =(category: CategoryDocument) => downloadJson(category, category.title, 'kategoria');
