import { useEffect, useRef, useState, type ChangeEvent } from 'react';
import { errorMessage, saveContent, type Topic } from './api';

const levels = ['A1', 'A2', 'B1', 'B2', 'C1', 'C2'];
const pageSize = 30;
const maxSelection = 2000;
const stateLabels = { NEW: 'Từ mới', RESTORE: 'Có thể nhập lại', DUPLICATE: 'Trùng', ERROR: 'Lỗi dữ liệu' };

type Entry = {
  number: number; level: string; sourceId: string | null;
  word: string | null; phonetic: string | null; meaningVi: string | null;
  exampleEn: string | null; exampleVi: string | null;
};
type ImportResult = {
  newCount: number; restorableCount: number; duplicateCount: number; errorCount: number; importedCount: number;
  rows: { number: number; word: string; state: keyof typeof stateLabels; message: string | null }[];
};

function asRecord(value: unknown): Record<string, unknown> {
  return value && typeof value === 'object' ? value as Record<string, unknown> : {};
}

function readText(value: unknown): string | null {
  return typeof value === 'string' ? value.trim() || null : null;
}

function readEntries(value: unknown) {
  if (!Array.isArray(value) || !value.length) throw new Error('Tệp JSON phải chứa danh sách mục từ Word Atlas.');
  const groups = new Map<string, Entry[]>();
  let skipped = 0;
  value.forEach((item: unknown, index) => {
    const row = asRecord(item);
    const group = readText(row.topic);
    if (!group) {
      skipped++;
      return;
    }
    const example = asRecord(Array.isArray(row.ex) ? row.ex[0] : null);
    const entry = {
      number: index + 1, level: readText(row.cefr) ?? '', sourceId: readText(row.id),
      word: readText(row.w), phonetic: readText(row.uk) ?? readText(row.us), meaningVi: readText(row.meaningVi),
      exampleEn: readText(example.en), exampleVi: readText(row.exampleVi),
    };
    const groupEntries = groups.get(group);
    if (groupEntries) groupEntries.push(entry);
    else groups.set(group, [entry]);
  });
  if (!groups.size) throw new Error('Không tìm thấy nhóm từ vựng (topic) trong tệp.');
  return { groups, skipped };
}

export function VocabularyImport({ topics, topicId, disabled, cancel, complete }: {
  topics: Topic[]; topicId: string; disabled: boolean; cancel: () => void; complete: (notice: string) => void;
}) {
  const [file, setFile] = useState<ReturnType<typeof readEntries>>();
  const [group, setGroup] = useState('');
  const [target, setTarget] = useState(topicId);
  const [level, setLevel] = useState('');
  const [search, setSearch] = useState('');
  const [page, setPage] = useState(1);
  const [amount, setAmount] = useState('');
  const [selected, setSelected] = useState(new Set<number>());
  const [selectedOnly, setSelectedOnly] = useState(false);
  const [preview, setPreview] = useState<ImportResult>();
  const previewImportCount = preview ? preview.newCount + (preview.restorableCount ?? 0) : 0;
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const upload = useRef<HTMLInputElement>(null);
  const openPreview = useRef<HTMLButtonElement>(null);
  const summary = useRef<HTMLParagraphElement>(null);
  const alert = useRef<HTMLParagraphElement>(null);

  useEffect(() => { upload.current?.focus(); }, []);

  const groupEntries = file?.groups.get(group) ?? [];
  const destination = topics.find(topic => String(topic.id) === target);
  const query = search.trim().toLowerCase();
  const filtered = groupEntries.filter(row => (!level || (level === 'A1–A2' ? ['A1', 'A2'].includes(row.level) : row.level === level))
    && (!query || row.word?.toLowerCase().includes(query)));
  const shown = selectedOnly ? filtered.filter(row => selected.has(row.number)) : filtered;
  const pageCount = Math.max(1, Math.ceil(shown.length / pageSize));
  const currentPage = Math.min(page, pageCount);
  const amountNumber = Number(amount);
  const maxQuickPick = Math.min(maxSelection, filtered.length);

  function chooseGroup(value: string) {
    setGroup(value);
    setLevel('');
    setSearch('');
    setPage(1);
    setAmount('');
    setSelectedOnly(false);
    setSelected(new Set());
  }

  function showError(failure: unknown) {
    setError(errorMessage(failure));
    requestAnimationFrame(() => alert.current?.focus());
  }

  async function loadFile(event: ChangeEvent<HTMLInputElement>) {
    const source = event.currentTarget.files?.[0];
    setFile(undefined);
    chooseGroup('');
    setError('');
    if (!source) return;
    setBusy(true);
    try {
      if (source.size > 20 * 1024 * 1024) throw new Error('Tệp JSON phải nhỏ hơn hoặc bằng 20 MB.');
      const content = await source.text();
      let data: unknown;
      try {
        data = JSON.parse(content);
      } catch {
        throw new Error('Tệp không đúng định dạng JSON.');
      }
      const parsed = readEntries(data);
      setFile(parsed);
      if (parsed.groups.size === 1) chooseGroup(parsed.groups.keys().next().value ?? '');
    } catch (failure) {
      event.target.value = '';
      showError(failure);
    } finally {
      setBusy(false);
    }
  }

  function toggle(number: number) {
    setSelected(previous => {
      const next = new Set(previous);
      if (next.has(number)) next.delete(number);
      else if (next.size < maxSelection) next.add(number);
      return next;
    });
  }

  async function send(save: boolean) {
    setError('');
    if (!target) return showError(new Error('Hãy chọn chủ đề đích.'));
    setBusy(true);
    try {
      const entries = groupEntries.filter(row => selected.has(row.number)).map(row => ({
        sourceId: row.sourceId, word: row.word, phonetic: row.phonetic,
        meaningVi: row.meaningVi, exampleEn: row.exampleEn, exampleVi: row.exampleVi,
      }));
      const result = await saveContent<ImportResult>(save ? 'vocabulary/import' : 'vocabulary/import/preview', undefined,
        { topicId: Number(target), entries });
      if (save) {
        setPreview(undefined);
        setSelected(new Set());
        setSelectedOnly(false);
        complete(`Đã nhập và xuất bản ${result.importedCount} từ trong chủ đề ${destination?.name}. Bỏ qua ${result.duplicateCount} từ trùng và ${result.errorCount} mục lỗi.`);
      } else {
        setPreview(result);
        requestAnimationFrame(() => summary.current?.focus());
      }
    } catch (failure) {
      showError(failure);
    } finally {
      setBusy(false);
    }
  }

  return <section className="editor vocabulary-import" aria-labelledby="import-title">
    <div className="section-head">
      <div>
        <h2 id="import-title">Nhập từ vựng từ JSON</h2>
        <p className="muted">Dùng tệp Word Atlas đã bổ sung nghĩa tiếng Việt.</p>
      </div>
      <button type="button" onClick={cancel} disabled={busy}>Đóng</button>
    </div>
    {error && <p ref={alert} tabIndex={-1} role="alert" className="error">{error}</p>}
    <fieldset disabled={disabled || busy}>
      <div hidden={!!preview}>
        <div className="import-fields">
          <label>Tệp JSON<input ref={upload} type="file" accept=".json,application/json" onChange={loadFile} /></label>
          <label>Chủ đề đích<select value={target} onChange={event => setTarget(event.target.value)}>
            <option value="">Chọn chủ đề trong ứng dụng</option>
            {topics.map(topic => <option key={topic.id} value={topic.id}>{topic.name}</option>)}
          </select></label>
          {file && <label>Nhóm từ trong tệp<select value={group} onChange={event => chooseGroup(event.target.value)}>
            <option value="">Chọn nhóm</option>
            {[...file.groups.keys()].sort().map(key => <option key={key} value={key}>{key} ({file.groups.get(key)?.length})</option>)}
          </select></label>}
        </div>
        {file && file.skipped > 0 && <p className="muted">Có {file.skipped} mục thiếu nhóm từ trong tệp.</p>}
        {group && <>
          <div className="import-fields import-tools">
            <label>Trình độ<select value={level} onChange={event => { setLevel(event.target.value); setPage(1); }}>
              <option value="">Tất cả trình độ</option>
              {['A1–A2', ...levels].map(value => <option key={value}>{value}</option>)}
            </select></label>
            <label>Tìm từ tiếng Anh<input type="search" value={search} onChange={event => { setSearch(event.target.value); setPage(1); }} /></label>
            <div className="import-quick-pick">
              <label>Số từ chọn nhanh<input type="number" min={1} max={maxQuickPick} step={1} value={amount}
                onChange={event => setAmount(event.target.value)} /></label>
              <button type="button" disabled={!Number.isInteger(amountNumber) || amountNumber < 1 || amountNumber > maxQuickPick}
                onClick={() => {
                  setSelected(new Set(filtered.slice(0, amountNumber).map(row => row.number)));
                  setPage(1);
                }}>Chọn nhanh</button>
            </div>
          </div>
          <p className="muted"><small>Chọn nhanh thay danh sách đã tích bằng các từ đầu tiên theo bộ lọc.</small></p>
          <div className="import-toolbar actions">
            <p role="status"><strong>Đã chọn {selected.size} từ</strong> · {filtered.length}/{groupEntries.length} mục khớp bộ lọc trong nhóm {group}</p>
            <label className="import-checkbox"><input type="checkbox" checked={selectedOnly}
              onChange={event => { setSelectedOnly(event.target.checked); setPage(1); }} /> Chỉ hiện từ đã chọn</label>
          </div>
          {shown.length ? <>
            <div className="table-wrap import-table" role="region" tabIndex={0} aria-label="Từ vựng trong tệp">
              <table>
                <thead><tr><th scope="col">Chọn</th><th scope="col">Từ và nghĩa</th><th scope="col">CEFR</th><th scope="col">Ví dụ tiếng Anh</th></tr></thead>
                <tbody>{shown.slice((currentPage - 1) * pageSize, currentPage * pageSize).map(row => <tr key={row.number}>
                  <td><input type="checkbox" aria-label={'Chọn ' + (row.word ?? 'mục ' + row.number)} checked={selected.has(row.number)}
                    disabled={selected.size >= maxSelection && !selected.has(row.number)} onChange={() => toggle(row.number)} /></td>
                  <th scope="row"><span lang="en">{row.word ?? 'Mục ' + row.number}</span><small>{row.meaningVi ?? 'Thiếu nghĩa tiếng Việt'}</small></th>
                  <td>{row.level || '—'}</td><td lang="en">{row.exampleEn ?? '—'}</td>
                </tr>)}</tbody>
              </table>
            </div>
            {pageCount > 1 && <div className="actions import-pagination" aria-label="Phân trang từ vựng">
              <button type="button" disabled={currentPage <= 1} onClick={() => setPage(currentPage - 1)}>Trang trước</button>
              <span aria-live="polite">Trang {currentPage}/{pageCount}</span>
              <button type="button" disabled={currentPage >= pageCount} onClick={() => setPage(currentPage + 1)}>Trang sau</button>
            </div>}
          </> : <p className="empty">Không có mục từ nào trong danh sách đang hiển thị.</p>}
          <button ref={openPreview} className="primary" type="button" disabled={!selected.size || !target}
            onClick={() => void send(false)}>Xem trước khi nhập</button>
        </>}
      </div>
      {preview && <>
        <p ref={summary} tabIndex={-1} role="status" className="notice">
          {destination?.name} · {preview.newCount} từ mới
          {preview.restorableCount > 0 && <> · {preview.restorableCount} từ có thể nhập lại</>}
          {' · '}{preview.duplicateCount} từ trùng · {preview.errorCount} mục lỗi
        </p>
        {destination?.status !== 'PUBLISHED' && <p className="muted">Người học sẽ thấy từ mới khi chủ đề đích được xuất bản.</p>}
        <div className="actions import-confirm">
          <button type="button" className="primary" disabled={!previewImportCount} onClick={() => void send(true)}>
            Nhập {previewImportCount} từ và xuất bản
          </button>
          <button type="button" onClick={() => {
            setPreview(undefined);
            setError('');
            requestAnimationFrame(() => openPreview.current?.focus());
          }}>Quay lại chọn từ</button>
        </div>
        <div className="table-wrap import-table" role="region" tabIndex={0} aria-label="Kết quả xem trước">
          <table>
            <thead><tr><th scope="col">Từ vựng</th><th scope="col">Kết quả</th></tr></thead>
            <tbody>{preview.rows.map(row => <tr key={row.number}>
              <th scope="row">{row.word || 'Mục đã chọn số ' + row.number}</th>
              <td>{stateLabels[row.state]}{row.message && <div><small>{row.message}</small></div>}</td>
            </tr>)}</tbody>
          </table>
        </div>
      </>}
    </fieldset>
    {busy && <p role="status" className="muted">Đang xử lý…</p>}
    <p className="muted"><small>Dữ liệu từ <a href="https://github.com/designfuchen/word-atlas">Word Atlas contributors</a>
      {' · '}<a href="https://creativecommons.org/licenses/by/4.0/">CC BY 4.0</a> · Đã bổ sung nghĩa tiếng Việt.</small></p>
  </section>;
}
