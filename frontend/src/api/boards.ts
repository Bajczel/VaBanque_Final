import type { RoundType } from '../realtime/protocol';
import { downloadJson } from './download';
import { apiFetch } from './http';

/** Board content: the same JSON as the import/export file format (backend BoardDocument). */
export interface BoardDocument {
  schemaVersion?: number;
  title: string;
  description: string | null;
  rounds: BoardRound[];
}

export interface BoardRound {
  type: RoundType;
  categories: BoardCategory[];
}

export interface BoardCategory {
  title: string;
  questions: BoardQuestion[];
}

export interface BoardQuestion {
  value: number;
  prompt: string;
  answer: string;
  mediaUrl: string | null;
  alternatives: string[];
}

export interface BoardSummary {
  id: string;
  title: string;
  description: string | null;
  rounds: number;
  categories: number;
  questions: number;
  hasFinal: boolean;
  updatedAt: string;
  /** The owner's username (null for a board from before host accounts). */
  ownerName: string | null;
  /** Whether the logged-in host owns the board: only then it can be edited or deleted. */
  mine: boolean;
}

export interface BoardDetails {
  id: string;
  /** Send back with the next update (detects edits from another window). */
  version: number;
  updatedAt: string;
  ownerName: string | null;
  mine: boolean;
  board: BoardDocument;
}

export const listBoards = () => apiFetch<BoardSummary[]>('/api/boards');

export const getBoard = (id: string) => apiFetch<BoardDetails>(`/api/boards/${id}`);

/** Create, also used to import an exported JSON file. */
export const createBoard = (board: BoardDocument) =>
  apiFetch<BoardDetails>('/api/boards', { method: 'POST', body: JSON.stringify(board) });

export const updateBoard = (id: string, version: number, board: BoardDocument) =>
  apiFetch<BoardDetails>(`/api/boards/${id}`, { method: 'PUT', body: JSON.stringify({ version, board }) });

export const deleteBoard = (id: string) => apiFetch<void>(`/api/boards/${id}`, { method: 'DELETE' });

/** Title of a copy, within the title length limit (120 for a board, 80 for a category). */
export const copyTitle = (title: string, maxLength = 120) => {
  const suffix = ' (kopia)';
  return title.slice(0, maxLength - suffix.length) + suffix;
};

/** Saves a copy of another host's board as the logged-in host's own board. */
export const copyBoard = (board: BoardDocument) => createBoard({ ...board, title: copyTitle(board.title) });

/** Downloads the board as a JSON file (the import format). */
export const downloadBoard = (board: BoardDocument) => downloadJson(board, board.title, 'tablica');
