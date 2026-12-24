/** The page's language (one HTML file each) and the words the scripts add to it. */
export const EN = document.documentElement.lang === "en", t = (ko, en) => EN ? en : ko;
