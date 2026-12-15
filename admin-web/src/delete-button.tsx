import { useEffect, useId, useRef, useState } from 'react';

export function DeleteButton({ label, title, description = 'Thao tác này không thể hoàn tác.', disabled, onDelete }: {
  label: string;
  title: string;
  description?: string;
  disabled: boolean;
  onDelete: () => void;
}) {
  const [open, setOpen] = useState(false);
  const dialog = useRef<HTMLDialogElement>(null);
  const titleId = useId();
  const descriptionId = useId();

  useEffect(() => {
    if (open) dialog.current?.showModal();
  }, [open]);

  return <>
    <button type="button" className="danger" disabled={disabled} aria-label={label} aria-haspopup="dialog"
      onClick={event => { event.currentTarget.focus(); setOpen(true); }}>Xoá</button>
    {open && <dialog ref={dialog} className="delete-dialog" aria-labelledby={titleId}
      aria-describedby={descriptionId} onClose={event => {
        setOpen(false);
        if (event.currentTarget.returnValue === 'delete' && !disabled) onDelete();
      }}>
      <h2 id={titleId}>{title}</h2>
      <p id={descriptionId}>{description}</p>
      <form method="dialog" className="actions">
        <button value="cancel" autoFocus>Huỷ</button>
        <button className="danger" value="delete">Xác nhận xoá</button>
      </form>
    </dialog>}
  </>;
}
