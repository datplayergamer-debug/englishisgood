function doPost(e) {
  const reply = value => ContentService.createTextOutput(value);
  try {
    const key = PropertiesService.getScriptProperties().getProperty("RESET_MAIL_SECRET");
    if (!key || key.length < 32) return reply("NO");
    const parts = e.postData.contents.split("|");
    if (parts.length !== 5) return reply("NO");
    const [time, nonce, email, code, signature] = parts;
    if (!/^\d{13}$/.test(time) || Math.abs(Date.now()-Number(time)) > 120000 ||
        !/^[a-f0-9-]{36}$/.test(nonce) || !/^\d{6}$/.test(code) ||
        !/^[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\.[a-zA-Z]{2,}$/.test(email)) return reply("NO");
    const expected = Utilities.base64Encode(Utilities.computeHmacSha256Signature(
      parts.slice(0,4).join("|"), key, Utilities.Charset.UTF_8));
    let diff = signature.length ^ expected.length;
    for (let i=0; i<expected.length; i++) diff |= signature.charCodeAt(i) ^ expected.charCodeAt(i);
    if (diff) return reply("NO");
    const lock = LockService.getScriptLock();
    lock.waitLock(5000);
    try {
      const cache = CacheService.getScriptCache();
      if (cache.get(nonce)) return reply("NO");
      cache.put(nonce,"1",300);
    } finally { lock.releaseLock(); }
    MailApp.sendEmail(email, "Mã đặt lại mật khẩu – Improve Your English",
      "Mã xác minh: " + code + "\nMã có hiệu lực 10 phút. Nếu bạn không yêu cầu đặt lại mật khẩu, hãy bỏ qua email này.");
    return reply("OK");
  } catch (err) { return reply("NO"); }
}
