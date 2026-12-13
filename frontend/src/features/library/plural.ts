/** "1 pytanie", "3 pytania", "5 pytań", "12 pytań", "22 pytania". */
export function questionsLabel(n: number) {
  const lastTwo = n % 100;
  const last = n % 10;
  if (n === 1) return '1 pytanie';
  if (last >= 2 && last <= 4 && (lastTwo < 12 || lastTwo > 14)) return `${n} pytania`;
  return `${n} pytań`;
}
