import { useEffect, useRef, useState, useSyncExternalStore, type FormEvent } from 'react';
import { createRoot } from 'react-dom/client';
import {
  deleteContent, errorMessage, getSession, getSignInMessage, listContent, login, logout, saveContent,
  statusLabels as labels, subscribe, type Status, type Topic, type Word,
} from './api';
import { Quizzes } from './quizzes';
import { Stories } from './stories';
import { LearningSettingsPanel } from './learning-settings';
import { DeleteButton } from './delete-button';
import { VocabularyImport } from './vocabulary-import';
import './styles.css';

type Resource = 'topics' | 'vocabulary';
type Item = Topic | Word;

function Login() {
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const data = new FormData(event.currentTarget);
    setError('');
    setBusy(true);
    try {
      await login(String(data.get('email')), String(data.get('password')));
    } catch (failure) {
      setError(errorMessage(failure));
    } finally {
      setBusy(false);
    }
  }

  return <main className="login">
    <div className="login-panel">
      <p className="brand">Improve Your Eng</p>
      <h1>Đăng nhập quản trị</h1>
      <p className="muted">Dùng tài khoản ADMIN để quản lý chủ đề, từ vựng, Quiz và truyện.</p>
      {getSignInMessage() && <p role="status" className="notice">{getSignInMessage()}</p>}
      <form onSubmit={submit}>
        <label>Email<input name="email" type="email" autoComplete="username" maxLength={255} required /></label>
        <label>Mật khẩu<input name="password" type="password" autoComplete="current-password" maxLength={72} required /></label>
        {error && <p role="alert" className="error">{error}</p>}
        <button className="primary" disabled={busy}>{busy ? 'Đang đăng nhập…' : 'Đăng nhập'}</button>
      </form>
    </div>
  </main>;
}

const topicFields = [
  { key: 'name', label: 'Tên chủ đề', max: 150, required: true },
  { key: 'description', label: 'Mô tả', multiline: true },
];
const wordFields = [
  { key: 'word', label: 'Từ tiếng Anh', max: 120, required: true },
  { key: 'phonetic', label: 'Phiên âm', max: 120, required: true },
  { key: 'meaningVi', label: 'Nghĩa tiếng Việt', max: 500, multiline: true, required: true },
  { key: 'exampleEn', label: 'Ví dụ tiếng Anh', multiline: true, required: true },
  { key: 'exampleVi', label: 'Bản dịch ví dụ', multiline: true },
];

function Editor({ resource, item, busy, cancel, save }: {
  resource: Resource; item?: Item; busy: boolean;
  cancel: () => void; save: (item: Item | undefined, data: object) => Promise<boolean>;
}) {
  const [errors, setErrors] = useState<Record<string, string>>({});
  const form = useRef<HTMLFormElement>(null);
  const fields = resource === 'topics' ? topicFields : wordFields;

  useEffect(() => {
    form.current?.querySelector<HTMLElement>('input, select')?.focus();
  }, []);

  function clearError(key: string) {
    if (errors[key]) setErrors(previous => ({ ...previous, [key]: '' }));
  }

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const data = Object.fromEntries(new FormData(event.currentTarget));
    const next: Record<string, string> = {};
    const values: Record<string, string> = {};
    for (const field of fields) {
      const value = String(data[field.key] || '').trim();
      if (field.required && !value) next[field.key] = 'Vui lòng nhập trường này.';
      else if (field.max && [...value].length > field.max) next[field.key] = `Tối đa ${field.max} ký tự.`;
      else if (!field.max && new TextEncoder().encode(value).length > 65_535) next[field.key] = 'Nội dung quá dài.';
      values[field.key] = value;
    }
    setErrors(next);
    const first = Object.keys(next)[0];
    if (first) {
      (form.current?.elements.namedItem(first) as HTMLElement | null)?.focus();
      return;
    }
    await save(item, values);
  }

  return <section className="editor" aria-labelledby="editor-title">
    <h2 id="editor-title">{item ? 'Sửa' : 'Tạo'} {resource === 'topics' ? 'chủ đề' : 'từ vựng'}</h2>
    <form ref={form} onSubmit={submit} noValidate>
      <fieldset disabled={busy}>
        {fields.map(field => {
          const control = {
            id: 'input-' + field.key,
            name: field.key,
            defaultValue: (item as unknown as Record<string, string | null> | undefined)?.[field.key] ?? '',
            required: field.required,
            onChange: () => clearError(field.key),
            'aria-invalid': Boolean(errors[field.key]),
            'aria-describedby': errors[field.key] ? 'field-' + field.key : undefined,
          };
          return <div key={field.key} className="field">
            <label htmlFor={control.id}>{field.label}{!field.required && <small> (tùy chọn)</small>}</label>
            {field.multiline ? <textarea {...control} rows={2} /> : <input {...control} />}
            {errors[field.key] && <span id={'field-' + field.key} className="field-error">{errors[field.key]}</span>}
          </div>;
        })}
        <div className="actions">
          <button className="primary">{busy ? 'Đang lưu…' : item ? 'Lưu thay đổi' : 'Tạo bản nháp'}</button>
          <button type="button" onClick={cancel}>Hủy</button>
        </div>
      </fieldset>
    </form>
  </section>;
}

function Content({ resource, topicId, filter, openWords, disabled }: {
  resource: Resource; topicId: string; filter: (id: string) => void;
  openWords: (id: number) => void; disabled: boolean;
}) {
  const [topics, setTopics] = useState<Topic[]>([]);
  const [words, setWords] = useState<Word[]>([]);
  const [editor, setEditor] = useState<{ item?: Item } | null>(null);
  const [importing, setImporting] = useState(false);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const [attempt, setAttempt] = useState(0);
  const [loaded, setLoaded] = useState(false);
  const trigger = useRef<HTMLElement>(null);
  const feedback = useRef<HTMLParagraphElement>(null);
  const success = useRef<HTMLParagraphElement>(null);
  const create = useRef<HTMLButtonElement>(null);
  const isTopics = resource === 'topics';
  const wordPath = 'vocabulary' + (topicId ? '?topicId=' + topicId : '');

  useEffect(() => {
    let active = true;
    setLoading(true);
    setError('');
    Promise.all([
      listContent<Topic[]>('topics'),
      isTopics ? Promise.resolve([]) : listContent<Word[]>(wordPath),
    ]).then(([nextTopics, nextWords]) => {
      if (!active) return;
      if (!isTopics && topicId && !nextTopics.some(topic => String(topic.id) === topicId)) {
        filter('');
        return;
      }
      setTopics(nextTopics);
      setWords(nextWords);
      setLoaded(true);
    }).catch(failure => {
      if (active) setError(errorMessage(failure));
    }).finally(() => {
      if (active) setLoading(false);
    });
    return () => { active = false; };
  }, [attempt, filter, isTopics, topicId, wordPath]);

  function closeEditor() {
    setEditor(null);
    requestAnimationFrame(() => (trigger.current || create.current)?.focus());
  }

  async function save(item: Item | undefined, data: object, status?: Status) {
    setBusy(true);
    setError('');
    setNotice('');
    try {
      const saved = await saveContent<Item>(resource, item?.id, { ...data, status });
      if ('name' in saved) {
        setTopics(previous => item ? previous.map(row => row.id === saved.id ? saved : row) : [saved, ...previous]);
      } else {
        setWords(previous => previous.map(row => row.id === saved.id ? saved : row));
      }
      setNotice(status ? labels[status] + '.' : item ? 'Đã lưu thay đổi.' : 'Đã tạo bản nháp.');
      if (status) requestAnimationFrame(() => success.current?.focus());
      else closeEditor();
      return true;
    } catch (failure) {
      setError(errorMessage(failure));
      requestAnimationFrame(() => feedback.current?.focus());
      return false;
    } finally {
      setBusy(false);
    }
  }

  async function remove(id: number) {
    setBusy(true);
    setError('');
    setNotice('');
    try {
      await deleteContent(resource, id);
      if (isTopics) {
        setTopics(previous => previous.filter(row => row.id !== id));
      } else {
        setWords(previous => previous.filter(row => row.id !== id));
      }
      setNotice(isTopics ? 'Đã xoá chủ đề và nội dung thuộc chủ đề.' : 'Đã xoá từ vựng.');
      requestAnimationFrame(() => success.current?.focus());
    } catch (failure) {
      setError(errorMessage(failure));
      requestAnimationFrame(() => feedback.current?.focus());
    } finally {
      setBusy(false);
    }
  }

  const rows = isTopics ? topics : words;
  const blocked = busy || disabled;
  const editing = !!editor || importing;
  return <section aria-labelledby="section-title">
    <div className="section-head">
      <div>
        <h1 id="section-title">{isTopics ? 'Chủ đề' : 'Từ vựng'}</h1>
        <p className="muted">{isTopics ? 'Sắp xếp nội dung học theo chủ đề.' : 'Biên tập từ, phiên âm, nghĩa và ví dụ.'}</p>
      </div>
      <div className="actions">
        {!isTopics && <button className="primary" disabled={blocked || loading || !loaded || editing || !topics.length}
          onClick={event => { trigger.current = event.currentTarget; setNotice(''); setImporting(true); }}>
          Nhập từ JSON
        </button>}
        {isTopics && <button ref={create} className="primary" disabled={blocked || !loaded || editing}
          onClick={event => { trigger.current = event.currentTarget; setEditor({}); }}>
          Tạo chủ đề
        </button>}
      </div>
    </div>
    {!isTopics && <div className="filter">
      <label htmlFor="topic-filter">Lọc theo chủ đề</label>
      <select id="topic-filter" value={topicId} onChange={event => filter(event.target.value)} disabled={blocked || editing || loading}>
        <option value="">Tất cả chủ đề</option>
        {topics.map(topic => <option key={topic.id} value={topic.id}>{topic.name}</option>)}
      </select>
    </div>}
    {notice && <p ref={success} tabIndex={-1} role="status" className="notice">{notice}</p>}
    {error && <p ref={feedback} tabIndex={-1} role="alert" className="error">{error}</p>}
    {editor && <Editor resource={resource} item={editor.item}
      busy={blocked} cancel={closeEditor} save={save} />}
    {importing && <VocabularyImport topics={topics} topicId={topicId} disabled={blocked}
      cancel={() => { setImporting(false); requestAnimationFrame(() => trigger.current?.focus()); }}
      complete={message => {
        setNotice(message);
        setAttempt(previous => previous + 1);
        requestAnimationFrame(() => success.current?.focus());
      }} />}
    {loading ? <p role="status" className="empty">Đang tải dữ liệu…</p>
      : !loaded ? <button onClick={() => setAttempt(attempt + 1)}>Tải lại</button>
      : !rows.length ? <p className="empty">{isTopics ? 'Chưa có chủ đề.' : topics.length
        ? 'Chưa có từ vựng trong danh sách này.' : 'Hãy tạo chủ đề trước khi thêm từ vựng.'}</p>
      : <div className="table-wrap" role="region" tabIndex={0} aria-label={isTopics ? 'Danh sách chủ đề' : 'Danh sách từ vựng'}>
        <table>
          <thead><tr><th scope="col">{isTopics ? 'Tên chủ đề' : 'Từ và nghĩa'}</th>
            <th scope="col">Trạng thái</th><th scope="col">{isTopics ? 'Từ đã xuất bản' : 'Chủ đề'}</th>
            <th scope="col">Thao tác</th></tr></thead>
          <tbody>{rows.map(item => {
            const name = 'name' in item ? item.name : item.word;
            return <tr key={item.id}>
              <th scope="row"><span>{name}</span><small>{'name' in item ? item.description : item.meaningVi}</small></th>
              <td><span className={'badge ' + item.status.toLowerCase()}>{labels[item.status]}</span></td>
              <td>{'name' in item ? item.publishedWordCount : topics.find(topic => topic.id === item.topicId)?.name}</td>
              <td><div className="actions">
                <button disabled={blocked || editing} aria-label={'Sửa ' + name}
                  onClick={event => { trigger.current = event.currentTarget; setEditor({ item }); }}>Sửa</button>
                {'name' in item && <button disabled={blocked || editing} aria-label={'Từ vựng của ' + name}
                  onClick={() => openWords(item.id)}>Từ vựng</button>}
                {item.status !== 'PUBLISHED' && <button disabled={blocked || editing} aria-label={'Xuất bản ' + name}
                  onClick={() => void save(item, item, 'PUBLISHED')}>Xuất bản</button>}
                {item.status !== 'HIDDEN' && <button disabled={blocked || editing} aria-label={'Ẩn ' + name}
                  onClick={() => void save(item, item, 'HIDDEN')}>Ẩn</button>}
                <DeleteButton disabled={blocked || editing} label={'Xoá ' + name}
                  title={`Xoá ${isTopics ? 'chủ đề' : 'từ vựng'} “${name}”?`}
                  description={isTopics ? 'Từ vựng, quiz và truyện thuộc chủ đề này cũng sẽ bị gỡ khỏi danh sách. Thao tác này không thể hoàn tác.' : undefined}
                  onDelete={() => void remove(item.id)} />
              </div></td>
            </tr>;
          })}</tbody>
        </table>
      </div>}
  </section>;
}

function Workspace({ displayName }: { displayName: string }) {
  const [resource, setResource] = useState<Resource | 'quizzes' | 'stories' | 'settings'>('topics');
  const [topicId, setTopicId] = useState('');
  const [signingOut, setSigningOut] = useState(false);
  const [error, setError] = useState('');

  async function signOut() {
    setSigningOut(true);
    setError('');
    try {
      await logout();
    } catch (failure) {
      setError(errorMessage(failure));
    } finally {
      setSigningOut(false);
    }
  }

  return <>
    <header className="topbar">
      <div className="shell topbar-inner">
        <div><div className="brand">Improve Your Eng</div><small>Quản trị nội dung</small></div>
        <div className="account"><span>{displayName}</span>
          <button onClick={() => void signOut()} disabled={signingOut}>{signingOut ? 'Đang đăng xuất…' : 'Đăng xuất'}</button></div>
      </div>
    </header>
    <main className="shell workspace">
      <nav aria-label="Quản trị nội dung">
        <button aria-current={resource === 'topics' ? 'page' : undefined} onClick={() => setResource('topics')}>Chủ đề</button>
        <button aria-current={resource === 'vocabulary' ? 'page' : undefined}
          onClick={() => setResource('vocabulary')}>Từ vựng</button>
        <button aria-current={resource === 'quizzes' ? 'page' : undefined}
          onClick={() => setResource('quizzes')}>Quiz</button>
        <button aria-current={resource === 'stories' ? 'page' : undefined}
          onClick={() => setResource('stories')}>Truyện</button>
        <button aria-current={resource === 'settings' ? 'page' : undefined}
          onClick={() => setResource('settings')}>Cấu hình học tập</button>
      </nav>
      {error && <p className="error" role="alert">{error}</p>}
      {resource === 'quizzes' ? <Quizzes disabled={signingOut} />
        : resource === 'stories' ? <Stories disabled={signingOut} />
        : resource === 'settings' ? <LearningSettingsPanel disabled={signingOut} />
        : <Content key={resource + topicId} resource={resource} topicId={topicId} filter={setTopicId}
          disabled={signingOut} openWords={id => { setTopicId(String(id)); setResource('vocabulary'); }} />}
    </main>
  </>;
}

function App() {
  const session = useSyncExternalStore(subscribe, getSession);
  return session ? <Workspace displayName={session.user.displayName} /> : <Login />;
}

createRoot(document.getElementById('root')!).render(<App />);
