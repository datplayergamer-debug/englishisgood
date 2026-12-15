export type Status = 'DRAFT' | 'PUBLISHED' | 'HIDDEN';
export const statusLabels = { DRAFT: 'Nháp', PUBLISHED: 'Đã xuất bản', HIDDEN: 'Đã ẩn' };

export type Topic = {
  id: number;
  name: string;
  description: string | null;
  status: Status;
  publishedWordCount: number;
};

export type Word = {
  id: number;
  topicId: number;
  word: string;
  phonetic: string;
  meaningVi: string;
  exampleEn: string;
  exampleVi: string | null;
  status: Status;
};

type Session = {
  accessToken: string;
  refreshToken: string;
  user: { displayName: string; role: string };
};

class ApiError extends Error {
  constructor(readonly status: number, message: string) {
    super(message);
  }
}

async function request<T>(path: string, options: RequestInit, token?: string): Promise<T> {
  const headers = new Headers(options.headers);
  if (options.body) headers.set('Content-Type', 'application/json');
  if (token) headers.set('Authorization', `Bearer ${token}`);
  let response;
  try {
    response = await fetch('/api/v1' + path, { ...options, headers, cache: 'no-store' });
  } catch {
    throw new ApiError(0, 'Không kết nối được Backend. Hãy kiểm tra kết nối rồi thử lại.');
  }
  if (!response.ok) {
    const body = await response.json().catch(() => null);
    throw new ApiError(response.status, body?.message || 'Backend chưa phản hồi đúng. Vui lòng thử lại.');
  }
  return response.status === 204 ? undefined as T : response.json();
}

const post = (data: object) => ({ method: 'POST', body: JSON.stringify(data) });

let session: Session | null = null;
let signInMessage = '';
let generation = 0;
let refreshing: Promise<Session> | undefined;
const listeners = new Set<() => void>();

function setSession(next: Session | null, message = '') {
  if (!next || !session) {
    generation++;
    refreshing = undefined;
  }
  session = next;
  signInMessage = message;
  listeners.forEach(listener => listener());
}

export const getSession = () => session;
export const getSignInMessage = () => signInMessage;
export function subscribe(listener: () => void) {
  listeners.add(listener);
  return () => { listeners.delete(listener); };
}

export async function login(email: string, password: string) {
  const next = await request<Session>('/auth/login', post({ email, password }));
  if (next.user.role !== 'ADMIN') throw new ApiError(403, 'Website chỉ dành cho tài khoản ADMIN.');
  setSession(next);
}

function renew(previous: Session): Promise<Session> {
  if (!refreshing) {
    const started = generation;
    refreshing = request<Session>('/auth/refresh', post({ refreshToken: previous.refreshToken }))
      .then(next => {
        if (next.user.role !== 'ADMIN') throw new ApiError(403, 'Tài khoản không còn quyền ADMIN.');
        if (started !== generation) throw new ApiError(401, 'Phiên đăng nhập đã thay đổi.');
        setSession(next);
        return next;
      })
      .catch(error => {
        if (started === generation) setSession(null, 'Không thể gia hạn phiên. Vui lòng đăng nhập lại.');
        throw error;
      })
      .finally(() => { if (started === generation) refreshing = undefined; });
  }
  return refreshing;
}

async function authenticated<T>(path: string, options: RequestInit = {}): Promise<T> {
  const previous = session;
  const started = generation;
  if (!previous) throw new ApiError(401, 'Vui lòng đăng nhập lại.');
  try {
    return await request<T>(path, options, previous.accessToken);
  } catch (error) {
    if (!(error instanceof ApiError) || error.status !== 401 || !session || started !== generation) throw error;
    const next = session === previous ? await renew(previous) : session;
    if (started !== generation) throw error;
    try {
      return await request<T>(path, options, next.accessToken);
    } catch (retryError) {
      if (retryError instanceof ApiError && retryError.status === 401 && session === next) {
        setSession(null, 'Phiên đăng nhập đã hết hiệu lực. Vui lòng đăng nhập lại.');
      }
      throw retryError;
    }
  }
}

export async function logout() {
  const started = generation;
  await authenticated('/auth/logout', { method: 'POST' });
  if (started === generation) setSession(null, 'Đã đăng xuất.');
}

export function listContent<T>(path: string) {
  return authenticated<T>('/admin/' + path);
}

export function saveContent<T>(resource: string, id: number | undefined, data: object) {
  return authenticated<T>('/admin/' + resource + (id === undefined ? '' : '/' + id), {
    method: id === undefined ? 'POST' : 'PUT',
    body: JSON.stringify(data),
  });
}

export function deleteContent(resource: 'stories' | 'quizzes' | 'topics' | 'vocabulary', id: number) {
  return authenticated<void>(`/admin/${resource}/${id}`, { method: 'DELETE' });
}

export function quizAction<T>(id: number, action: 'draft' | 'publish' | 'hide', data?: object) {
  return authenticated<T>('/admin/quizzes/' + id + '/' + action, { method: 'POST', body: JSON.stringify(data) });
}

export function generateQuiz<T>(topicId: number, questionCount: number) {
  return authenticated<T>('/admin/quizzes/generate', {
    method: 'POST',
    body: JSON.stringify({ topicId, questionCount }),
  });
}

export function storyAction<T>(id: number, action: 'draft' | 'publish' | 'hide', data?: object) {
  return authenticated<T>('/admin/stories/' + id + '/' + action, { method: 'POST', body: JSON.stringify(data) });
}

export function errorMessage(error: unknown) {
  return error instanceof Error ? error.message : 'Có lỗi xảy ra. Vui lòng thử lại.';
}

export type PlanLevel = { minutes: number; completionBonus: number; extraCap: number };
export type LearningSettings = {
  revision: number;
  settings: {
    daily: { taskPoints: number; easy: PlanLevel; medium: PlanLevel; hard: PlanLevel };
    badges: { streak7: boolean; streak30: boolean; days100: boolean; hardPlan: boolean };
    item: { available: boolean; price: number; capacity: number };
  };
};

export function saveLearningSettings(data: LearningSettings) {
  return authenticated<LearningSettings>('/admin/learning-settings', { method: 'PUT', body: JSON.stringify(data) });
}
