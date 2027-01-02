const WEIGHTS = [1, 3, 7, 1, 3, 7, 1, 3, 5]

/** What is wrong with a business number as typed, or null; the same check as the service's. An empty one is fine. */
export function businessNumberProblem(typed: string): string | null {
  const digits = typed.replace(/[\s-]/g, '')
  if (!digits) return null
  if (!/^\d{10}$/.test(digits)) return '사업자번호는 숫자 열 자리입니다.'
  const sum = WEIGHTS.reduce((all, weight, i) => all + Number(digits[i]) * weight, 0) + Math.floor((Number(digits[8]) * 5) / 10)
  return (10 - (sum % 10)) % 10 === Number(digits[9]) ? null : '사업자번호가 맞지 않습니다. 사업자등록증과 대조하세요.'
}

export const sameNumber = (a: string | null, b: string | null) => Boolean(a && b && a.replace(/\D/g, '') === b.replace(/\D/g, ''))
