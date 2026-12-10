import { useEffect, useRef, useState } from "react";
import Icon from "../components/UI/Icons";
import { chatAPI, getSession } from "../lib/api";
import { handleExpiredSession } from "../features/requests/requestHelpers";
import "./ChatWidget.css";

const GREETING =
  "Hi! I'm Cog, your CogOnline assistant. Ask me how to register, request a document, " +
  "pay a fee, or track a request.";

/**
 * Floating "Cog" help assistant. Questions are sent to the backend (/api/chat),
 * which calls Google Gemini server-side — the API key never reaches the browser.
 */
export default function ChatWidget() {
  const [open, setOpen] = useState(false);
  const [messages, setMessages] = useState([{ from: "bot", text: GREETING }]);
  const [input, setInput] = useState("");
  const [busy, setBusy] = useState(false);
  const endRef = useRef(null);

  useEffect(() => {
    if (open) endRef.current?.scrollIntoView({ block: "end" });
  }, [messages, open]);

  const session = getSession();
  if (!session?.token) return null;

  async function send(e) {
    e.preventDefault();
    const text = input.trim();
    if (!text || busy) return;
    setMessages((m) => [...m, { from: "user", text }]);
    setInput("");
    setBusy(true);
    try {
      const { data } = await chatAPI.ask(text);
      setMessages((m) => [...m, { from: "bot", text: data.reply }]);
    } catch (err) {
      if (handleExpiredSession(err)) return;
      setMessages((m) => [
        ...m,
        {
          from: "bot",
          text: "Sorry, I couldn't reach the assistant just now. Please try again in a moment.",
          error: true,
        },
      ]);
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="cw">
      {open && (
        <section className="cw-panel" role="dialog" aria-label="Cog assistant">
          <header className="cw-head">
            <span className="cw-avatar" aria-hidden="true">
              <Icon name="message-circle" size={16} />
            </span>
            <div className="cw-head-text">
              <strong>Cog</strong>
              <span>Assistant</span>
            </div>
            <button
              type="button"
              className="cw-close"
              aria-label="Close assistant"
              onClick={() => setOpen(false)}
            >
              <Icon name="close" size={16} />
            </button>
          </header>

          <div className="cw-body">
            {messages.map((m, i) => (
              <div key={i} className={`cw-msg cw-msg-${m.from}${m.error ? " cw-msg-error" : ""}`}>
                {m.text}
              </div>
            ))}
            {busy && <div className="cw-msg cw-msg-bot cw-typing">Cog is typing…</div>}
            <div ref={endRef} />
          </div>

          <form className="cw-form" onSubmit={send}>
            <input
              className="cw-input"
              type="text"
              maxLength={1000}
              value={input}
              onChange={(e) => setInput(e.target.value)}
              placeholder="Ask Cog a question…"
              aria-label="Message"
            />
            <button
              type="submit"
              className="cw-send"
              disabled={busy || !input.trim()}
              aria-label="Send message"
            >
              <Icon name="send" size={16} />
            </button>
          </form>
        </section>
      )}

      <button
        type="button"
        className="cw-toggle"
        aria-label={open ? "Close assistant" : "Open Cog assistant"}
        onClick={() => setOpen((v) => !v)}
      >
        <Icon name={open ? "close" : "message-circle"} size={22} />
      </button>
    </div>
  );
}
