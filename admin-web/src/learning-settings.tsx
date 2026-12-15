import { useEffect, useState, type FormEvent } from 'react';
import { errorMessage, listContent, saveLearningSettings, type LearningSettings, type PlanLevel } from './api';

const levels = [['easy', 'Dễ'], ['medium', 'Trung bình'], ['hard', 'Khó']] as const;
const badges = [
  ['streak7', 'Bền bỉ 7 ngày'],
  ['streak30', 'Chuỗi 30 ngày'],
  ['days100', '100 ngày hoàn thành phiếu'],
  ['hardPlan', 'Hoàn thành phiếu Khó'],
] as const;

function NumberField({ label, name, value, min, max }: {
  label: string; name: string; value: number; min: number; max: number;
}) {
  return <label className="field">{label}
    <input name={name} type="number" inputMode="numeric" min={min} max={max} step={1}
      defaultValue={value} required />
  </label>;
}

export function LearningSettingsPanel({ disabled }: { disabled: boolean }) {
  const [data, setData] = useState<LearningSettings>();
  const [request, setRequest] = useState(0);
  const [busy, setBusy] = useState(true);
  const [error, setError] = useState('');
  const [saved, setSaved] = useState(false);

  useEffect(() => {
    let active = true;
    listContent<LearningSettings>('learning-settings')
      .then(result => { if (active) setData(result); })
      .catch(failure => { if (active) setError(errorMessage(failure)); })
      .finally(() => { if (active) setBusy(false); });
    return () => { active = false; };
  }, [request]);

  function reload() {
    setBusy(true);
    setData(undefined);
    setError('');
    setSaved(false);
    setRequest(value => value + 1);
  }

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!data || busy || disabled) return;
    const form = new FormData(event.currentTarget);
    const number = (key: string) => Number(form.get(key));
    const level = (key: string): PlanLevel => ({
      minutes: number(key + '-minutes'),
      completionBonus: number(key + '-bonus'),
      extraCap: number(key + '-cap'),
    });
    setBusy(true);
    setError('');
    setSaved(false);
    try {
      setData(await saveLearningSettings({
        revision: data.revision,
        settings: {
          daily: { taskPoints: number('task-points'), easy: level('easy'), medium: level('medium'), hard: level('hard') },
          badges: {
            streak7: form.has('streak7'), streak30: form.has('streak30'),
            days100: form.has('days100'), hardPlan: form.has('hardPlan'),
          },
          item: { available: form.has('item-available'), price: number('item-price'), capacity: number('item-capacity') },
        },
      }));
      setSaved(true);
    } catch (failure) {
      setError(errorMessage(failure));
    } finally {
      setBusy(false);
    }
  }

  return <section className="editor learning-settings" aria-busy={busy}>
    <h1>Cấu hình học tập</h1>
    {error && <p className="error" role="alert">{error}</p>}
    {saved && <p className="notice" role="status">Đã lưu cấu hình học tập.</p>}
    {!data && (busy ? <p role="status">Đang tải cấu hình…</p>
      : <button type="button" disabled={disabled} onClick={reload}>Thử lại</button>)}
    {data && <form onSubmit={submit} onChange={() => setSaved(false)}>
      <fieldset disabled={busy || disabled}>
        <h2>Phiếu ngày và điểm thưởng</h2>
        <p className="muted">Áp dụng cho phiếu được tạo sau khi lưu.</p>
        <NumberField label="Điểm mỗi nhiệm vụ" name="task-points" value={data.settings.daily.taskPoints} min={1} max={1000} />
        <div className="settings-levels">
          {levels.map(([key, label]) => <fieldset className="quiz-question" key={key}>
            <legend>{label}</legend>
            <NumberField label="Thời lượng (phút)" name={key + '-minutes'} value={data.settings.daily[key].minutes} min={1} max={180} />
            <NumberField label="Thưởng hoàn thành" name={key + '-bonus'} value={data.settings.daily[key].completionBonus} min={0} max={10000} />
            <NumberField label="Trần điểm học thêm" name={key + '-cap'} value={data.settings.daily[key].extraCap} min={0} max={10000} />
          </fieldset>)}
        </div>
        <h2>Danh mục huy hiệu</h2>
        <p className="muted">Tạm dừng trao huy hiệu không ảnh hưởng đến huy hiệu đã nhận.</p>
        {badges.map(([key, label]) => <label className="settings-check" key={key}>
          <input type="checkbox" name={key} defaultChecked={data.settings.badges[key]} />{label}
        </label>)}
        <h2>Vật phẩm đổi điểm</h2>
        <fieldset className="quiz-question">
          <legend>Thẻ đóng băng Streak</legend>
          <NumberField label="Giá đổi (điểm)" name="item-price" value={data.settings.item.price} min={1} max={10000} />
          <NumberField label="Giới hạn sở hữu" name="item-capacity" value={data.settings.item.capacity} min={1} max={99} />
          <label className="settings-check"><input type="checkbox" name="item-available"
            defaultChecked={data.settings.item.available} />Đang mở bán</label>
        </fieldset>
        <div className="actions">
          <button className="primary" type="submit">{busy ? 'Đang lưu…' : 'Lưu cấu hình'}</button>
          {error && <button type="button" onClick={reload}>Tải lại cấu hình</button>}
        </div>
      </fieldset>
    </form>}
  </section>;
}
