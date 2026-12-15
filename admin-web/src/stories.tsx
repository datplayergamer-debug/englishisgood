import { useEffect, useRef, useState } from 'react';
import { deleteContent, errorMessage, listContent, saveContent, statusLabels, storyAction } from './api';
import { DeleteButton } from './delete-button';
import type { Status, Topic, Word } from './api';

type StorySummary = {
  id: number; topicId: number; topicName: string; title: string; status: Status;
  replacesStoryId: number | null; superseded: boolean;
};
type StoryDetail = { story: StorySummary; content: string; translationVi: string | null; keywords: Keyword[] };
type Range = { start: number; end: number };
type Keyword = Range & { vocabularyId: number };
type Preview = { title: string; translationVi: string | null; sentenceCount: number; template: string; answers: string[]; wordBank: string[] };
type Mode = 'read' | 'easy' | 'hard';

export function Stories({ disabled }: { disabled: boolean }) {
  const [catalog, setCatalog] = useState<{ stories: StorySummary[]; topics: Topic[] }>();
  const [error, setError] = useState('');
  const [reload, setReload] = useState(0);
  const [showGeneration, setShowGeneration] = useState(false);
  const [editor, setEditor] = useState<{ detail: StoryDetail; generated?: boolean }>();
  const [topicFilter, setTopicFilter] = useState('');
  const [busy, setBusy] = useState(false);
  const [notice, setNotice] = useState('');
  const success = useRef<HTMLParagraphElement>(null);
  const feedback = useRef<HTMLParagraphElement>(null);
  const generate = useRef<HTMLButtonElement>(null);
  const trigger = useRef<HTMLButtonElement>(null);
  const editing = !!editor || showGeneration;
  const blocked = disabled || busy || editing;
  const rows = catalog?.stories.filter(story => !topicFilter || String(story.topicId) === topicFilter);

  useEffect(() => {
    let active = true;
    setError('');
    Promise.all([listContent<StorySummary[]>('stories'), listContent<Topic[]>('topics')])
      .then(([stories, topics]) => { if (active) setCatalog({ stories, topics }); })
      .catch(failure => { if (active) setError(errorMessage(failure)); });
    return () => { active = false; };
  }, [reload]);

  async function run(action: () => Promise<void>) {
    setBusy(true);
    setError('');
    setNotice('');
    try {
      await action();
    } catch (failure) {
      setError(errorMessage(failure));
      requestAnimationFrame(() => feedback.current?.focus());
    } finally {
      setBusy(false);
    }
  }

  function refresh(message = '') {
    setNotice(message);
    setReload(current => current + 1);
  }

  function remove(story: StorySummary) {
    void run(async () => {
      await deleteContent('stories', story.id);
      setCatalog(current => current && { ...current, stories: current.stories.filter(item => item.id !== story.id) });
      refresh('Đã xoá truyện.');
      requestAnimationFrame(() => success.current?.focus());
    });
  }

  function closeEditor(message?: string) {
    setEditor(undefined);
    if (message) {
      refresh(message);
      requestAnimationFrame(() => success.current?.focus());
    } else {
      requestAnimationFrame(() => (trigger.current?.isConnected ? trigger.current : generate.current)?.focus());
    }
  }

  function open(story: StorySummary, button: HTMLButtonElement) {
    trigger.current = button;
    void run(async () => {
      const detail = story.status === 'DRAFT'
        ? await listContent<StoryDetail>('stories/' + story.id)
        : await storyAction<StoryDetail>(story.id, 'draft');
      setEditor({ detail });
      if (detail.story.id !== story.id) setReload(current => current + 1);
    });
  }

  const publishedTopics = catalog?.topics.filter(topic => topic.status === 'PUBLISHED' && topic.publishedWordCount >= 5) ?? [];
  return <section aria-labelledby="story-title">
    <div className="section-head">
      <div>
        <h1 id="story-title">Truyện</h1>
        <p className="muted">Biên tập và xuất bản truyện theo chủ đề.</p>
      </div>
      <div className="actions">
        <button ref={generate} className="primary" disabled={blocked || !catalog}
          onClick={event => {
            trigger.current = event.currentTarget;
            setShowGeneration(true);
            setError('');
            setNotice('');
          }}>Sinh truyện bằng AI</button>
      </div>
    </div>
    <div className="filter">
      <label htmlFor="story-topic-filter">Lọc theo chủ đề</label>
      <select id="story-topic-filter" value={topicFilter} disabled={blocked || !catalog}
        onChange={event => { setNotice(''); setTopicFilter(event.target.value); }}>
        <option value="">Tất cả chủ đề</option>
        {catalog?.topics.map(topic => <option key={topic.id} value={topic.id}>{topic.name}</option>)}
      </select>
    </div>
    {notice && <p ref={success} tabIndex={-1} className="notice" role="status">{notice}</p>}
    {error && <>
      <p ref={feedback} tabIndex={-1} className="error" role="alert">{error}</p>
      {!catalog && <button disabled={disabled || busy} onClick={() => refresh()}>Tải lại danh sách</button>}
    </>}
    {showGeneration && <section className="editor" aria-labelledby="story-generate-heading">
      <h2 id="story-generate-heading">Sinh truyện bằng AI</h2>
      <form onSubmit={event => {
        event.preventDefault();
        if (disabled || busy) return;
        const topicId = Number(new FormData(event.currentTarget).get('topicId'));
        if (!publishedTopics.some(topic => topic.id === topicId)) return;
        void run(async () => {
          const detail = await saveContent<StoryDetail>('stories/generate', undefined, { topicId });
          setShowGeneration(false);
          setEditor({ detail, generated: true });
          setTopicFilter(String(detail.story.topicId));
          refresh('Đã tạo bản nháp. Hãy kiểm tra nội dung và bản dịch trước khi xuất bản.');
        });
      }}>
        <fieldset disabled={disabled || busy}>
          <label className="field">Chủ đề
            <select name="topicId" autoFocus required
              defaultValue={publishedTopics.some(topic => String(topic.id) === topicFilter) ? topicFilter : ''}>
              <option value="">Chọn chủ đề</option>
              {publishedTopics.map(topic => <option key={topic.id} value={topic.id}>{topic.name}</option>)}
            </select>
          </label>
          {!publishedTopics.length && <p className="muted">Cần một chủ đề có ít nhất 5 từ vựng đã xuất bản.</p>}
          <div className="actions">
            <button className="primary" disabled={!publishedTopics.length}>Sinh bản nháp</button>
            <button type="button" onClick={() => {
              setShowGeneration(false);
              setError('');
              requestAnimationFrame(() => generate.current?.focus());
            }}>Quay lại</button>
          </div>
        </fieldset>
        {busy && <p role="status">Đang sinh truyện và bản dịch…</p>}
      </form>
    </section>}
    {editor && <StoryEditor initial={editor.detail}
      generated={editor.generated === true} disabled={disabled} close={closeEditor} />}
    {!rows ? !error && <p role="status">Đang tải danh sách truyện…</p>
      : !rows.length ? <p className="empty">Chưa có truyện trong danh sách này.</p>
      : <div className="table-wrap" role="region" tabIndex={0} aria-label="Danh sách truyện">
        <table className="story-table" role="table">
        <thead><tr><th scope="col">Tiêu đề</th><th scope="col">Chủ đề</th><th scope="col">Trạng thái</th>
          <th scope="col">Thao tác</th></tr></thead>
        <tbody role="rowgroup">{rows.map(story => <tr key={story.id} role="row">
          <th scope="row" role="rowheader">{story.title}</th><td>{story.topicName}</td>
          <td><span className={'badge ' + story.status.toLowerCase()}>{statusLabels[story.status]}</span>
            {story.superseded && <small className="story-version">Đã có bản thay thế</small>}</td>
          <td><div className="actions">
            {!story.superseded && <button disabled={blocked} aria-label={'Sửa ' + story.title}
              onClick={event => open(story, event.currentTarget)}>
              {story.status === 'DRAFT' ? 'Sửa' : 'Sửa qua bản nháp'}
            </button>}
            {story.status === 'PUBLISHED' &&
              <button disabled={blocked} onClick={() => void run(async () => {
                const updated = await storyAction<StorySummary>(story.id, 'hide');
                setCatalog(current => current && {
                  ...current, stories: current.stories.map(item => item.id === updated.id ? updated : item),
                });
                refresh('Đã ẩn truyện.');
              })}>Ẩn truyện</button>}
            {story.status !== 'PUBLISHED' && !story.superseded &&
              <button disabled={blocked} onClick={() => void run(async () => {
                const updated = await storyAction<StorySummary>(story.id, 'publish');
                setCatalog(current => current && {
                  ...current, stories: current.stories.map(item => item.id === updated.id ? updated : item),
                });
                refresh('Đã xuất bản truyện.');
                requestAnimationFrame(() => success.current?.focus());
              })}>Xuất bản</button>}
            <DeleteButton disabled={blocked} label={'Xoá truyện ' + story.title}
              title={`Xoá truyện “${story.title}”?`} onDelete={() => remove(story)} />
          </div></td>
        </tr>)}</tbody>
      </table></div>}
  </section>;
}

function StoryEditor({ initial, generated, disabled, close }: {
  initial: StoryDetail; generated: boolean;
  disabled: boolean; close: (message?: string) => void;
}) {
  const topicId = initial.story.topicId;
  const [title, setTitle] = useState(initial.story.title);
  const [content, setContent] = useState(initial.content);
  const [translationVi, setTranslationVi] = useState(initial.translationVi ?? '');
  const [selection, setSelection] = useState<Range>({ start: 0, end: 0 });
  const [words, setWords] = useState<Word[]>();
  const [wordId, setWordId] = useState('');
  const [keywords, setKeywords] = useState<Keyword[]>(initial.keywords);
  const [wordError, setWordError] = useState('');
  const [reload, setReload] = useState(0);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const [busy, setBusy] = useState(false);
  const [preview, setPreview] = useState<Preview>();
  const titleInput = useRef<HTMLInputElement>(null);
  const feedback = useRef<HTMLParagraphElement>(null);

  useEffect(() => titleInput.current?.focus(), []);

  useEffect(() => {
    let active = true;
    setWordError('');
    listContent<Word[]>('vocabulary?topicId=' + topicId)
      .then(items => { if (active) setWords(items); })
      .catch(failure => { if (active) setWordError(errorMessage(failure)); });
    return () => { active = false; };
  }, [topicId, reload]);

  function invalidatePreview() {
    setPreview(undefined);
    setError('');
  }

  function changeContent(next: string) {
    const updated = moveKeywords(content, next, keywords);
    setNotice(updated.length < keywords.length ? 'Đã bỏ dấu ở các từ khóa có nội dung vừa thay đổi.' : '');
    setKeywords(updated);
    setSelection({ start: 0, end: 0 });
    setContent(next);
    invalidatePreview();
  }

  const selected = content.slice(selection.start, selection.end);
  const selectedForm = selected.trim();
  const start = selection.start + selected.length - selected.trimStart().length;
  const end = start + selectedForm.length;

  function addKeyword() {
    if (keywords.some(keyword => keyword.start < end && start < keyword.end)) {
      setError('Đoạn đã chọn trùng với một từ khóa được đánh dấu.');
      return;
    }
    setKeywords([...keywords, { start, end, vocabularyId: Number(wordId) }].sort((a, b) => a.start - b.start));
    setNotice('');
    setWordId('');
    invalidatePreview();
  }

  async function act(action: 'preview' | 'save' | 'publish') {
    setBusy(true);
    setError('');
    setNotice('');
    const input = { topicId, title, content, translationVi, keywords };
    try {
      if (action === 'preview') {
        setPreview(undefined);
        setPreview(await saveContent<Preview>('stories/preview', undefined, input));
      } else if (action === 'save') {
        await saveContent<StoryDetail>('stories', initial.story.id, input);
        close('Đã lưu bản nháp.');
      } else if (generated) {
        await storyAction<StorySummary>(initial.story.id, 'publish', input);
        close('Đã xuất bản truyện.');
      }
    } catch (failure) {
      setError(errorMessage(failure));
      requestAnimationFrame(() => feedback.current?.focus());
    } finally {
      setBusy(false);
    }
  }

  return <section className="editor story-editor" aria-labelledby="story-editor-title">
    <h2 id="story-editor-title">Sửa bản nháp</h2>
    {initial.story.replacesStoryId && <p className="muted">
      Khi xuất bản bản nháp này, bản trước sẽ được ẩn.
    </p>}
    <form onSubmit={event => {
      event.preventDefault();
      if (disabled || busy) return;
      const action = (event.nativeEvent as SubmitEvent).submitter?.getAttribute('value');
      void act(action === 'preview' || action === 'publish' ? action : 'save');
    }}>
      <fieldset disabled={disabled || busy}>
        <label className="field">Tiêu đề truyện
          <input ref={titleInput} required maxLength={200} value={title} onChange={event => {
            setTitle(event.target.value);
            invalidatePreview();
          }} />
        </label>
        <label className="field"><span id="story-content-label">Nội dung truyện</span>
          <textarea aria-labelledby="story-content-label" rows={9} value={content} aria-describedby="story-selection-help"
            onChange={event => changeContent(event.target.value)} onSelect={event => {
              const { selectionStart, selectionEnd } = event.currentTarget;
              setSelection({ start: selectionStart, end: selectionEnd });
            }} />
        </label>
        <p id="story-selection-help" className="muted">
          Viết 10–15 câu. Chọn một từ hoặc cụm từ trong nội dung, rồi liên kết với từ vựng cùng chủ đề.
        </p>
        <p className="story-selection" aria-live="polite">
          {selectedForm ? <>Dạng từ đã chọn <strong>{selectedForm}</strong></> : 'Chưa chọn đoạn văn bản.'}
        </p>
        <label className="field"><span id="story-link-label">Từ vựng liên kết</span>
          <select aria-labelledby="story-link-label" value={wordId} onChange={event => setWordId(event.target.value)} disabled={!words?.length}>
            <option value="">Chọn từ vựng</option>
            {words?.map(word => <option key={word.id} value={word.id}>{word.word} · {word.meaningVi}</option>)}
          </select>
        </label>
        {wordError ? <div className="actions">
          <p role="alert">{wordError}</p>
          <button type="button" onClick={() => setReload(reload + 1)}>Tải lại từ vựng</button>
        </div> : !words ? <p role="status">Đang tải từ vựng…</p>
          : words?.length === 0 && <p className="muted">Chủ đề này chưa có từ vựng.</p>}
        <button type="button" disabled={!selectedForm || !wordId} onClick={addKeyword}>Đánh dấu từ khóa</button>
        <h2 className="story-keyword-title">Từ khóa ({keywords.length})</h2>
        {keywords.length > 0 && <ol className="story-keywords">
          {keywords.map(keyword => {
            const form = content.slice(keyword.start, keyword.end);
            return <li key={keyword.start}>
              <strong>{form}</strong> → {words?.find(word => word.id === keyword.vocabularyId)?.word}{' '}
              <button type="button" aria-label={'Bỏ dấu từ khóa ' + form} onClick={() => {
                setKeywords(keywords.filter(item => item !== keyword));
                setNotice('');
                invalidatePreview();
              }}>Bỏ dấu</button>
            </li>;
          })}
        </ol>}
        <label className="field">Bản dịch tiếng Việt
          <textarea rows={7} value={translationVi} onChange={event => {
            setTranslationVi(event.target.value);
            invalidatePreview();
          }} />
        </label>
        {notice && <p className="notice" role="status">{notice}</p>}
        {error && <p ref={feedback} tabIndex={-1} className="error" role="alert">{error}</p>}
        <div className="actions">
          <button className="primary" type="submit">{busy ? 'Đang xử lý…' : 'Lưu bản nháp'}</button>
          {generated
            ? <button type="submit" value="publish" disabled={keywords.length < 5}>Xuất bản</button>
            : <button type="button" onClick={() => close()}>Đóng bản nháp</button>}
          <button type="submit" value="preview">Kiểm tra và xem trước</button>
        </div>
      </fieldset>
    </form>
    {preview && <StoryPreview preview={preview} />}
  </section>;
}

function moveKeywords(before: string, after: string, keywords: Keyword[]) {
  if (!keywords.length || before === after) return keywords;
  let start = 0;
  while (start < before.length && start < after.length && before[start] === after[start]) start++;
  let end = before.length;
  let afterEnd = after.length;
  while (end > start && afterEnd > start && before[end - 1] === after[afterEnd - 1]) {
    end--;
    afterEnd--;
  }
  const delta = afterEnd - end;
  return keywords.filter(keyword => keyword.end <= start || keyword.start >= end).map(keyword =>
    keyword.end <= start ? keyword : { ...keyword, start: keyword.start + delta, end: keyword.end + delta });
}

function StoryPreview({ preview }: { preview: Preview }) {
  const [mode, setMode] = useState<Mode>('read');
  const modes: Record<Mode, string> = { read: 'Bản đọc', easy: 'Bài Dễ', hard: 'Bài Khó' };

  return <section className="story-preview" aria-labelledby="story-preview-title">
    <h2 id="story-preview-title">Xem trước · {preview.title}</h2>
    <p className="muted" role="status">{preview.sentenceCount} câu · {preview.answers.length} từ khóa</p>
    <div className="actions story-preview-modes" role="group" aria-label="Chế độ xem trước">
      {(Object.keys(modes) as Mode[]).map(value =>
        <button type="button" key={value} aria-pressed={mode === value}
          onClick={() => setMode(value)}>{modes[value]}</button>)}
    </div>
    {mode === 'easy' && <p><strong>Ngân hàng từ</strong> · {preview.wordBank.join(' · ')}</p>}
    <div className="story-preview-body" key={mode}>
      {preview.template.split(/\{\{([1-9][0-9]*)}}/).map((part, index) => index % 2 === 0
        ? part
        : mode === 'read' ? <mark key={index}>{preview.answers[Number(part) - 1]}</mark>
          : mode === 'easy' ? <select key={index} aria-label={'Ô trống ' + part} defaultValue="">
            <option value="">Ô {part}</option>
            {[...new Set(preview.wordBank)].map(word => <option key={word}>{word}</option>)}
          </select>
          : <input key={index} type="text" aria-label={'Ô trống ' + part} placeholder={part} maxLength={120} />)}
    </div>
    {mode === 'read' && preview.translationVi && <>
      <h3>Bản dịch tiếng Việt</h3>
      <div className="story-preview-body">{preview.translationVi}</div>
    </>}
  </section>;
}
