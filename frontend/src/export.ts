export function csvCell(value: unknown) {
  const text = String(value ?? '')
  // Spreadsheet programs can evaluate cells even when the CSV field is quoted.
  const plain = /^[\s\uFEFF]*[=+@-]/.test(text) ? "'" + text : text
  return '"' + plain.replace(/"/g, '""') + '"'
}

export function csv(rows: unknown[][]) {
  return '\ufeff' + rows.map(row => row.map(csvCell).join(',')).join('\r\n')
}
