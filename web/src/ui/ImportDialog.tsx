import { useState } from 'react'
import { useImport } from '../api/queries'
import { importMessage } from '../api/messages'
import { type Column, decodeCsv, type FileRow, parseCsv, readRows, templateHref } from '../model/csv'
import { Dialog, messageOf, Problem } from './common'

const SHOWN = 50

/** Reads a CSV, shows what would happen, and then imports it whole or not at all. */
export function ImportDialog({ projectId, kind, title, columns, onClose }: {
  projectId: string
  kind: 'crm-contacts' | 'crm-customers'
  title: string
  columns: Column[]
  onClose: () => void
}) {
  const trial = useImport(projectId, kind)
  const save = useImport(projectId, kind)
  const [file, setFile] = useState<{ rows: FileRow[]; ignored: string[] } | null>(null)
  const [problem, setProblem] = useState<string | null>(null)
  const cells = (file?.rows ?? []).map((one) => one.cells)
  const result = save.data ?? trial.data
  const notes = (result?.rows ?? []).flatMap((one, i) => one.message && file ? [{ line: file.rows[i].line, bad: one.status === 'problem', text: importMessage(one.message) }] : [])
    .sort((a, b) => Number(b.bad) - Number(a.bad))

  const choose = async (chosen: File | undefined) => {
    setFile(null)
    setProblem(null)
    trial.reset()
    save.reset()
    if (!chosen) return
    if (/\.xlsx?$/i.test(chosen.name)) return setProblem('엑셀 파일은 읽지 못합니다. 엑셀에서 “다른 이름으로 저장”을 눌러 CSV로 저장한 뒤 고르세요.')
    const read = readRows(parseCsv(decodeCsv(await chosen.arrayBuffer())), columns)
    if ('problem' in read) return setProblem(read.problem)
    setFile(read)
    trial.mutate({ rows: read.rows.map((one) => one.cells), dryRun: true })
  }

  if (save.data?.saved) {
    return <Dialog title={title} onClose={onClose}>
      <div className="stack"><p role="status">{save.data.created}건을 가져왔습니다.{save.data.same > 0 && ` 이미 있는 ${save.data.same}건은 건너뛰었습니다.`}</p>
        <p className="row end"><button type="button" className="primary" autoFocus onClick={onClose}>닫기</button></p></div>
    </Dialog>
  }
  return <Dialog title={title} onClose={onClose}>
    <div className="stack">
      <p className="hint">첫 줄에 {columns.map((one) => one.required ? `${one.name}(꼭)` : one.name).join(', ')} 칸이 있는 CSV 파일입니다. <a href={templateHref(columns)} download={`${title}.csv`}>빈 파일 받기</a></p>
      <label>CSV 파일<input type="file" accept=".csv,text/csv" onChange={(event) => choose(event.target.files?.[0])} /></label>
      <Problem text={problem ?? (trial.isError ? messageOf(trial.error) : save.isError ? messageOf(save.error) : null)} />
      {trial.isPending && <p role="status" className="hint">확인하는 중…</p>}
      {result && <p role="status">새로 넣을 것 <b>{result.created}건</b> · 이미 있어 건너뛸 것 {result.same}건 · 고칠 것 {result.problems}건</p>}
      {file && file.ignored.length > 0 && <p className="hint">가져오지 않는 칸: {file.ignored.join(', ')}</p>}
      {result && result.problems > 0 && <p className="late">고칠 줄이 있으면 하나도 넣지 않습니다. 파일을 고쳐 다시 고르세요.</p>}
      {notes.length > 0 && <ul className="plain notes" aria-label="살펴볼 줄" tabIndex={0}>{notes.slice(0, SHOWN).map((one) =>
        <li key={one.line} className={one.bad ? 'late' : 'hint'}>{one.line}번째 줄: {one.text}</li>)}
      {notes.length > SHOWN && <li className="hint">그 밖에 {notes.length - SHOWN}줄이 더 있습니다.</li>}</ul>}
      <p className="row end"><button type="button" onClick={onClose}>그만두기</button>
        <button type="button" className="primary" disabled={!result || result.problems > 0 || result.created === 0 || save.isPending}
          onClick={() => save.mutate({ rows: cells, dryRun: false })}>{result ? `${result.created}건 가져오기` : '가져오기'}</button></p>
    </div>
  </Dialog>
}
