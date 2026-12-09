import { useState } from "react";
import { ChatWindow } from "./components/ChatWindow";
import { KbView } from "./components/KbView";
import { LoginPicker } from "./components/LoginPicker";
import type { Citation } from "./components/MessageBubble";

export function App() {
  const [loggedIn, setLoggedIn] = useState(false);
  const [kb, setKb] = useState<Citation | null>(null);

  if (!loggedIn) {
    return (
      <main>
        <LoginPicker onLoggedIn={() => setLoggedIn(true)} />
      </main>
    );
  }

  return (
    <main>
      {kb !== null ? (
        <KbView docId={kb.docId} section={kb.section} onClose={() => setKb(null)} />
      ) : null}
      <div hidden={kb !== null}>
        <ChatWindow onOpenCitation={setKb} />
      </div>
    </main>
  );
}
