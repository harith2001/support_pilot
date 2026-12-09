import { useEffect, useRef, useState } from "react";
import { documentBody, renderMarkdown } from "../markdown";

export function KbView({
  docId,
  section,
  onClose,
}: {
  docId: string;
  section: string;
  onClose: () => void;
}) {
  const [html, setHtml] = useState("");
  const [failed, setFailed] = useState(false);
  const article = useRef<HTMLElement>(null);
  const safeDocId = /^[a-z0-9-]+$/.test(docId);

  useEffect(() => {
    let active = true;
    setFailed(false);
    setHtml("");
    if (!safeDocId) {
      setFailed(true);
      return;
    }
    fetch("/kb/" + docId + ".md")
      .then((response) => {
        if (!response.ok) {
          throw new Error("missing");
        }
        return response.text();
      })
      .then((raw) => {
        if (active) {
          setHtml(renderMarkdown(documentBody(raw)));
        }
      })
      .catch(() => {
        if (active) {
          setFailed(true);
        }
      });
    return () => {
      active = false;
    };
  }, [docId, safeDocId]);

  useEffect(() => {
    const root = article.current;
    if (root === null || html === "") {
      return;
    }
    const headings = root.querySelectorAll("h1, h2, h3, h4, h5, h6");
    for (const heading of headings) {
      if (heading.textContent === section) {
        heading.scrollIntoView();
        break;
      }
    }
  }, [html, section]);

  return (
    <section className="kb">
      <button type="button" onClick={onClose}>
        Back
      </button>
      {failed ? <p>The knowledge section is missing.</p> : null}
      <article ref={article} dangerouslySetInnerHTML={{ __html: html }} />
    </section>
  );
}
