/** Downloads `data` as a pretty-printed JSON file named after `title`. */
export function downloadJson(data: unknown, title: string, fallbackName: string) {
  const blob = new Blob([JSON.stringify(data, null, 2)], { type: 'application/json' });
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = `${slug(title) || fallbackName}.json`;
  link.click();
  URL.revokeObjectURL(url);
}

function slug(text: string) {
  return text
    .normalize('NFD')
    .replace(/\p{M}/gu, '')
    .replace(/ł/g, 'l')
    .replace(/Ł/g, 'L')
    .replace(/[^\w]+/g, '-')
    .replace(/^-|-$/g, '')
    .toLowerCase();
}
