import { citationHref } from "../chat-model.mjs";
import { renderMarkdown } from "../markdown";

export type Citation = {
  docId: string;
  section: string;
  title: string;
};

export function MessageBubble({
  role,
  text,
  citations,
  onOpenCitation,
}: {
  role: "user" | "assistant";
  text: string;
  citations: Citation[];
  onOpenCitation: (citation: Citation) => void;
}) {
  return (
    <article className={role === "user" ? "bubble user" : "bubble assistant"}>
      {role === "user" ? <p>{text}</p> : <div dangerouslySetInnerHTML={{ __html: renderMarkdown(text) }} />}
      {citations.length > 0 ? (
        <div className="chips">
          {citations.map((citation) => {
            const href = citationHref(citation.docId, citation.section);
            const label = citation.title !== "" ? citation.title : citation.section;
            if (href === null) {
              return <span key={citation.docId + citation.section}>{label}</span>;
            }
            return (
              <a
                key={citation.docId + citation.section}
                href={href}
                onClick={(event) => {
                  event.preventDefault();
                  onOpenCitation(citation);
                }}
              >
                {label}
              </a>
            );
          })}
        </div>
      ) : null}
    </article>
  );
}
