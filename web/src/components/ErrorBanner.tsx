export function ErrorBanner({ message }: { message: string }) {
  if (message === "") {
    return null;
  }
  return (
    <p className="banner" role="alert">
      {message}
    </p>
  );
}
