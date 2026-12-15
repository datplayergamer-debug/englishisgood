import { useEffect, useRef, useState, type FormEvent } from 'react';
import { deleteContent, errorMessage, generateQuiz, listContent, quizAction, saveContent, statusLabels, type Status, type Topic } from './api';
import { DeleteButton } from './delete-button';

type QuizSummary = {
  id: number;
  topicId: number;
  title: string;
  status: Status;
  replacesQuizId: number | null;
  everPublished: boolean;
  superseded: boolean;
  questionCount: number;
};

const options = ['A', 'B', 'C', 'D'] as const;
const minGeneratedQuestions = 4;
const maxGeneratedQuestions = 20;
const defaultGeneratedQuestions = 6;
type Question = {
  prompt: string;
  optionA: string;
  optionB: string;
  optionC: string;
  optionD: string;
  correctKey: typeof options[number] | '';
  explanation: string | null;
};
type QuizDetail = { quiz: QuizSummary; questions: Question[] };
type QuizInput = { topicId: number; title: string; questions: Question[] };
const blankQuestion: Question = {
  prompt: '', optionA: '', optionB: '', optionC: '', optionD: '', correctKey: '', explanation: null,
};

function QuizEditor({ detail, busy, save, publish, close }: {
  detail: QuizDetail; busy: boolean;
  save: (input: QuizInput) => Promise<void>; close: () => void;
  publish?: (input: QuizInput) => Promise<void>;
}) {
  const [questions, setQuestions] = useState(() =>
    detail.questions.map((question, key) => ({ key, question })));
  const nextKey = useRef(questions.length);
  const form = useRef<HTMLFormElement>(null);
  const readonly = detail.quiz.everPublished;

  useEffect(() => {
    form.current?.querySelector<HTMLElement>('input, button')?.focus();
  }, []);

  function change(key: number, field: keyof Question, value: string) {
    setQuestions(previous => previous.map(row => row.key === key
      ? { key, question: { ...row.question, [field]: value } } : row));
  }

  function focusField(name: string) {
    requestAnimationFrame(() => (form.current?.elements.namedItem(name) as HTMLElement | null)?.focus());
  }

  function addQuestion() {
    const key = nextKey.current++;
    setQuestions(previous => [...previous, { key, question: blankQuestion }]);
    focusField('prompt-' + key);
  }

  function removeQuestion(index: number) {
    const adjacent = questions[index + 1] ?? questions[index - 1];
    setQuestions(previous => previous.filter(row => row.key !== questions[index].key));
    focusField(adjacent ? 'prompt-' + adjacent.key : 'add-question');
  }

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (busy || readonly) return;
    const data = new FormData(event.currentTarget);
    const input = {
      title: String(data.get('title')),
      topicId: detail.quiz.topicId,
      questions: questions.map(row => row.question),
    };
    const submitter = (event.nativeEvent as SubmitEvent).submitter;
    if (publish && submitter?.getAttribute('value') === 'publish') void publish(input);
    else void save(input);
  }

  return <section className="editor" aria-labelledby="quiz-editor-title">
    <h2 id="quiz-editor-title">{readonly ? 'Xem phiên bản #' + detail.quiz.id : 'Sửa bản nháp'}</h2>
    <form ref={form} onSubmit={submit}>
      {readonly && <button type="button" onClick={close}>Đóng chi tiết</button>}
      <fieldset disabled={busy || readonly}>
        <label className="field">Tiêu đề Quiz
          <input name="title" defaultValue={detail.quiz.title} required maxLength={200} />
        </label>
        {questions.map(({ key, question }, index) => <fieldset key={key} className="quiz-question">
          <legend>Câu {index + 1}</legend>
          <label className="field">Nội dung câu hỏi
            <textarea name={'prompt-' + key} rows={2} value={question.prompt} required
              onChange={event => change(key, 'prompt', event.target.value)} />
          </label>
          {options.map(option => <label key={option} className="field">Phương án {option}
            <input value={question['option' + option as `option${typeof option}`]} required maxLength={500}
              onChange={event => change(key, `option${option}`, event.target.value)} />
          </label>)}
          <label className="field">Đáp án đúng
            <select value={question.correctKey} required onChange={event => change(key, 'correctKey', event.target.value)}>
              <option value="">Chọn đáp án</option>
              {options.map(option => <option key={option}>{option}</option>)}
            </select>
          </label>
          <label className="field">Giải thích <small>(tùy chọn)</small>
            <textarea value={question.explanation ?? ''} rows={2}
              onChange={event => change(key, 'explanation', event.target.value)} />
          </label>
          {!readonly && <button type="button" aria-label={'Bỏ câu ' + (index + 1)} onClick={() => removeQuestion(index)}>
            Bỏ câu
          </button>}
        </fieldset>)}
        {!readonly && <div className="actions">
          <button type="button" name="add-question" onClick={addQuestion}>Thêm câu hỏi</button>
          <button className="primary">{busy ? 'Đang xử lý…' : 'Lưu bản nháp'}</button>
          {publish
            ? <button type="submit" value="publish" disabled={!questions.length}>Xuất bản</button>
            : <button type="button" onClick={close}>Đóng bản nháp</button>}
        </div>}
      </fieldset>
    </form>
  </section>;
}

export function Quizzes({ disabled }: { disabled: boolean }) {
  const [topics, setTopics] = useState<Topic[]>([]);
  const [topicId, setTopicId] = useState('');
  const [rows, setRows] = useState<QuizSummary[]>([]);
  const [editor, setEditor] = useState<{ detail: QuizDetail; generated?: boolean } | null>(null);
  const [showGeneration, setShowGeneration] = useState(false);
  const [generationTopicId, setGenerationTopicId] = useState('');
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [loaded, setLoaded] = useState(false);
  const [revision, setRevision] = useState(0);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const trigger = useRef<HTMLButtonElement>(null);
  const generate = useRef<HTMLButtonElement>(null);
  const generationTopic = useRef<HTMLSelectElement>(null);
  const feedback = useRef<HTMLParagraphElement>(null);
  const success = useRef<HTMLParagraphElement>(null);
  const blocked = busy || disabled || loading;
  const candidates = topics.filter(topic =>
    topic.status === 'PUBLISHED' && topic.publishedWordCount >= minGeneratedQuestions);
  const generationTopicDetails = candidates.find(topic => String(topic.id) === generationTopicId);
  const maxQuestions = Math.min(maxGeneratedQuestions, generationTopicDetails?.publishedWordCount ?? 0);
  const editing = !!editor || showGeneration;
  const generatedQuizId = editor?.generated ? editor.detail.quiz.id : undefined;

  useEffect(() => {
    let active = true;
    setLoading(true);
    setError('');
    Promise.all([
      listContent<Topic[]>('topics'),
      listContent<QuizSummary[]>('quizzes' + (topicId ? '?topicId=' + topicId : '')),
    ]).then(([nextTopics, nextRows]) => {
      if (!active) return;
      setTopics(nextTopics);
      setRows(nextRows);
      setLoaded(true);
    }).catch(failure => {
      if (!active) return;
      setLoaded(false);
      setError(errorMessage(failure));
    }).finally(() => {
      if (active) setLoading(false);
    });
    return () => { active = false; };
  }, [topicId, revision]);

  function closeEditor() {
    setEditor(null);
    requestAnimationFrame(() => (trigger.current?.isConnected ? trigger.current : generate.current)?.focus());
  }

  function requestGeneration(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (blocked) return;
    const questionCount = Number(new FormData(event.currentTarget).get('questionCount'));
    if (!generationTopicDetails || !Number.isInteger(questionCount)
        || questionCount < minGeneratedQuestions || questionCount > maxQuestions) return;
    void run(async () => {
      const detail = await generateQuiz<QuizDetail>(generationTopicDetails.id, questionCount);
      setShowGeneration(false);
      setEditor({ detail, generated: true });
      setTopicId(String(detail.quiz.topicId));
      setRevision(previous => previous + 1);
      setNotice('Đã tạo bản nháp. Hãy kiểm tra câu hỏi và đáp án trước khi xuất bản.');
    });
  }

  async function run(work: () => Promise<void>) {
    setBusy(true);
    setError('');
    setNotice('');
    try {
      await work();
    } catch (failure) {
      setError(errorMessage(failure));
      requestAnimationFrame(() => feedback.current?.focus());
    } finally {
      setBusy(false);
    }
  }

  function open(row: QuizSummary, edit: boolean, button: HTMLButtonElement) {
    trigger.current = button;
    void run(async () => {
      const detail = edit && row.everPublished
        ? await quizAction<QuizDetail>(row.id, 'draft')
        : await listContent<QuizDetail>('quizzes/' + row.id);
      setEditor({ detail });
      if (detail.quiz.id !== row.id) setRevision(previous => previous + 1);
    });
  }

  function save(id: number, input: QuizInput) {
    return run(async () => {
      await saveContent<QuizDetail>('quizzes', id, input);
      setEditor(null);
      changed('Đã lưu bản nháp.');
    });
  }

  function publishDraft(id: number, input: QuizInput) {
    return run(async () => {
      await quizAction<QuizSummary>(id, 'publish', input);
      setEditor(null);
      changed('Đã xuất bản Quiz.');
    });
  }

  function changed(message: string) {
    setRevision(previous => previous + 1);
    setNotice(message);
    requestAnimationFrame(() => success.current?.focus());
  }

  function publishOrHide(id: number, action: 'publish' | 'hide') {
    return run(async () => {
      await quizAction<QuizSummary>(id, action);
      changed(action === 'publish' ? 'Đã xuất bản Quiz.' : 'Đã ẩn Quiz.');
    });
  }

  function remove(row: QuizSummary) {
    void run(async () => {
      await deleteContent('quizzes', row.id);
      setRows(current => current.filter(item => item.id !== row.id));
      changed('Đã xoá Quiz.');
    });
  }

  return <section aria-labelledby="quiz-title">
    <div className="section-head">
      <div>
        <h1 id="quiz-title">Quiz</h1>
        <p className="muted">Soạn câu hỏi và xuất bản đề theo chủ đề.</p>
      </div>
      <div className="actions">
        <button ref={generate} className="primary" disabled={blocked || editing || !loaded}
          onClick={event => {
            trigger.current = event.currentTarget;
            setNotice('');
            setError('');
            setGenerationTopicId(candidates.some(topic => String(topic.id) === topicId) ? topicId : '');
            setShowGeneration(true);
            requestAnimationFrame(() => generationTopic.current?.focus());
          }}>Sinh đề bằng AI</button>
      </div>
    </div>
    <div className="filter">
      <label htmlFor="quiz-topic-filter">Lọc theo chủ đề</label>
      <select id="quiz-topic-filter" value={topicId} disabled={blocked || editing}
        onChange={event => { setNotice(''); setTopicId(event.target.value); }}>
        <option value="">Tất cả chủ đề</option>
        {topics.map(topic => <option key={topic.id} value={topic.id}>{topic.name}</option>)}
      </select>
    </div>
    {notice && <p ref={success} tabIndex={-1} className="notice" role="status">{notice}</p>}
    {error && <p ref={feedback} tabIndex={-1} className="error" role="alert">{error}</p>}
    {showGeneration && <section className="editor" aria-labelledby="quiz-generate-title">
      <h2 id="quiz-generate-title">Sinh đề bằng AI</h2>
      <form onSubmit={requestGeneration}>
        <fieldset disabled={blocked}>
          <label className="field">Chủ đề
            <select ref={generationTopic} value={generationTopicId} required
              onChange={event => setGenerationTopicId(event.target.value)}>
              <option value="">Chọn chủ đề</option>
              {candidates.map(topic => <option key={topic.id} value={topic.id}>{topic.name}</option>)}
            </select>
          </label>
          <label className="field">Số lượng câu hỏi
            <select key={generationTopicId} name="questionCount" disabled={!maxQuestions} required
              defaultValue={maxQuestions ? Math.min(defaultGeneratedQuestions, maxQuestions) : ''}>
              {!maxQuestions && <option value="">Chọn chủ đề trước</option>}
              {Array.from({ length: Math.max(0, maxQuestions - minGeneratedQuestions + 1) }, (_, index) => {
                const count = minGeneratedQuestions + index;
                return <option key={count} value={count}>{count} câu</option>;
              })}
            </select>
          </label>
          {!candidates.length && <p className="muted">Cần một chủ đề có ít nhất 4 từ vựng đã xuất bản.</p>}
          <div className="actions">
            <button className="primary" disabled={!generationTopicDetails}>Sinh bản nháp</button>
            <button type="button" onClick={() => {
              setShowGeneration(false);
              setError('');
              requestAnimationFrame(() => generate.current?.focus());
            }}>Quay lại</button>
          </div>
        </fieldset>
        {busy && <p role="status">Đang sinh câu hỏi…</p>}
      </form>
    </section>}
    {editor && <QuizEditor detail={editor.detail}
      busy={busy || disabled} save={input => save(editor.detail.quiz.id, input)} close={closeEditor}
      publish={generatedQuizId === undefined ? undefined : input => publishDraft(generatedQuizId, input)} />}
    {loading ? <p className="empty" role="status">Đang tải Quiz…</p>
      : !loaded ? <button onClick={() => setRevision(previous => previous + 1)}>Tải lại</button>
      : !rows.length ? <p className="empty">Chưa có Quiz trong danh sách này.</p>
      : <div className="table-wrap" role="region" tabIndex={0} aria-label="Danh sách Quiz">
        <table>
          <thead><tr><th scope="col">Đề Quiz</th><th scope="col">Chủ đề</th><th scope="col">Trạng thái</th>
            <th scope="col">Số câu</th><th scope="col">Thao tác</th></tr></thead>
          <tbody>{rows.map(row => <tr key={row.id}>
            <th scope="row">{row.title}<small>#{row.id}{row.replacesQuizId && ' · Thay cho #' + row.replacesQuizId}</small></th>
            <td>{topics.find(topic => topic.id === row.topicId)?.name}</td>
            <td><span className={'badge ' + row.status.toLowerCase()}>{row.superseded ? 'Đã thay thế' : statusLabels[row.status]}</span></td>
            <td>{row.questionCount}</td>
            <td><div className="actions">
              {row.everPublished && <button disabled={blocked || editing} aria-label={'Xem ' + row.title}
                onClick={event => open(row, false, event.currentTarget)}>Xem</button>}
              {!row.superseded && <button disabled={blocked || editing} aria-label={'Sửa ' + row.title}
                onClick={event => open(row, true, event.currentTarget)}>{row.everPublished ? 'Sửa qua bản nháp' : 'Sửa'}</button>}
              {!row.superseded && row.status !== 'PUBLISHED' && <button disabled={blocked || editing}
                aria-label={'Xuất bản ' + row.title} onClick={() => void publishOrHide(row.id, 'publish')}>Xuất bản</button>}
              {row.status !== 'HIDDEN' && <button disabled={blocked || editing} aria-label={'Ẩn ' + row.title}
                onClick={() => void publishOrHide(row.id, 'hide')}>Ẩn</button>}
              <DeleteButton disabled={blocked || editing} label={'Xoá Quiz ' + row.title}
                title={`Xoá Quiz “${row.title}”?`} onDelete={() => remove(row)} />
            </div></td>
          </tr>)}</tbody>
        </table>
      </div>}
  </section>;
}
