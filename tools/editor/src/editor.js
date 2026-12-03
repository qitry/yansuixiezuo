/*
 * 燕随写作 — the Markdown editor page.
 *
 * CodeMirror owns the document, the selection and the undo history. Kotlin owns the file, the
 * settings and the toolbar; the only things crossing between them are the text (debounced), a
 * handful of formatting commands, and the typography settings. Keeping that boundary narrow is
 * what makes the editor replaceable without touching the reader.
 */
import { Compartment, EditorState, StateEffect, StateField } from "@codemirror/state";
import {
    Decoration,
    EditorView,
    WidgetType,
    drawSelection,
    highlightActiveLine,
    keymap,
    placeholder
} from "@codemirror/view";
import {
    HighlightStyle,
    StreamLanguage,
    bracketMatching,
    indentOnInput,
    syntaxHighlighting,
    syntaxTree
} from "@codemirror/language";
import {
    defaultKeymap,
    history,
    historyKeymap,
    indentWithTab,
    redo,
    undo
} from "@codemirror/commands";
import { closeBrackets, closeBracketsKeymap } from "@codemirror/autocomplete";
import {
    SearchQuery,
    findNext,
    findPrevious,
    replaceAll as replaceAllMatches,
    replaceNext as replaceNextMatch,
    searchKeymap,
    setSearchQuery
} from "@codemirror/search";
import { markdown, markdownLanguage } from "@codemirror/lang-markdown";
import { javascript } from "@codemirror/lang-javascript";
import { python } from "@codemirror/lang-python";
import { java } from "@codemirror/lang-java";
import { cpp } from "@codemirror/lang-cpp";
import { html } from "@codemirror/lang-html";
import { css } from "@codemirror/lang-css";
import { json } from "@codemirror/lang-json";
import { yaml } from "@codemirror/lang-yaml";
import { sql } from "@codemirror/lang-sql";
import { rust } from "@codemirror/lang-rust";
import { go } from "@codemirror/lang-go";
import { php } from "@codemirror/lang-php";
import { xml } from "@codemirror/lang-xml";
import { csharp, dart, kotlin, objectiveC, scala } from "@codemirror/legacy-modes/mode/clike";
import { shell } from "@codemirror/legacy-modes/mode/shell";
import { properties } from "@codemirror/legacy-modes/mode/properties";
import { ruby } from "@codemirror/legacy-modes/mode/ruby";
import { toml } from "@codemirror/legacy-modes/mode/toml";
import { dockerFile } from "@codemirror/legacy-modes/mode/dockerfile";
import { powerShell } from "@codemirror/legacy-modes/mode/powershell";
import { tags } from "@lezer/highlight";

const bridge = window.__yansuiBridge;
const RESOURCE_PREFIX = "/__mdr";

/** Above this, the page reports a dirty flag instead of pushing the whole text. */
const LARGE_DOCUMENT_CHARS = 512 * 1024;

const requestedTheme = new URLSearchParams(location.search).get("theme");
const initialTheme = requestedTheme ||
    (window.matchMedia("(prefers-color-scheme: dark)").matches ? "dark" : "light");

let documentPath = null;
let suppressChange = false;
let changeTimer = null;
let currentSettings = null;
let allowNetworkImages = false;
let currentLanguage = "markdown";
let documentRequest = 0;

const refreshImages = StateEffect.define();

function languageOf(support) {
    return support?.language ?? support;
}

const codeLanguages = {
    javascript: languageOf(javascript({ jsx: true })),
    js: languageOf(javascript({ jsx: true })),
    jsx: languageOf(javascript({ jsx: true })),
    typescript: languageOf(javascript({ typescript: true })),
    ts: languageOf(javascript({ typescript: true })),
    tsx: languageOf(javascript({ jsx: true, typescript: true })),
    python: languageOf(python()),
    py: languageOf(python()),
    java: languageOf(java()),
    c: languageOf(cpp()),
    h: languageOf(cpp()),
    cpp: languageOf(cpp()),
    "c++": languageOf(cpp()),
    csharp: languageOf(StreamLanguage.define(csharp)),
    cs: languageOf(StreamLanguage.define(csharp)),
    kotlin: languageOf(StreamLanguage.define(kotlin)),
    kt: languageOf(StreamLanguage.define(kotlin)),
    kts: languageOf(StreamLanguage.define(kotlin)),
    scala: languageOf(StreamLanguage.define(scala)),
    dart: languageOf(StreamLanguage.define(dart)),
    objectivec: languageOf(StreamLanguage.define(objectiveC)),
    objc: languageOf(StreamLanguage.define(objectiveC)),
    html: languageOf(html()),
    htm: languageOf(html()),
    css: languageOf(css()),
    scss: languageOf(css()),
    json: languageOf(json()),
    yaml: languageOf(yaml()),
    yml: languageOf(yaml()),
    sql: languageOf(sql()),
    rust: languageOf(rust()),
    rs: languageOf(rust()),
    go: languageOf(go()),
    golang: languageOf(go()),
    php: languageOf(php()),
    xml: languageOf(xml()),
    svg: languageOf(xml()),
    shell: languageOf(StreamLanguage.define(shell)),
    sh: languageOf(StreamLanguage.define(shell)),
    bash: languageOf(StreamLanguage.define(shell)),
    zsh: languageOf(StreamLanguage.define(shell)),
    ruby: languageOf(StreamLanguage.define(ruby)),
    rb: languageOf(StreamLanguage.define(ruby)),
    toml: languageOf(StreamLanguage.define(toml)),
    dockerfile: languageOf(StreamLanguage.define(dockerFile)),
    docker: languageOf(StreamLanguage.define(dockerFile)),
    powershell: languageOf(StreamLanguage.define(powerShell)),
    ps1: languageOf(StreamLanguage.define(powerShell)),
    // Configuration files: `#` and `;` are comments here, never Markdown headings.
    properties: languageOf(StreamLanguage.define(properties)),
    ini: languageOf(StreamLanguage.define(properties)),
    conf: languageOf(StreamLanguage.define(properties)),
    cfg: languageOf(StreamLanguage.define(properties)),
    editorconfig: languageOf(StreamLanguage.define(properties)),
    env: languageOf(StreamLanguage.define(properties)),
    gitignore: languageOf(StreamLanguage.define(shell)),
    gitattributes: languageOf(StreamLanguage.define(shell)),
    // Component files are close enough to HTML for the editor's purposes.
    vue: languageOf(html()),
    svelte: languageOf(html()),
    astro: languageOf(html())
};

/** The language extension a document switches to. Markdown is the only one with images. */
function languageSupport(language) {
    const id = String(language || "plaintext").toLowerCase();
    if (id === "markdown" || id === "md") {
        return markdown({
            base: markdownLanguage,
            // The callback receives the fence's info string (for example "js"), not an object.
            codeLanguages: info =>
                codeLanguages[String(info || "").trim().split(/\s+/)[0].toLowerCase()] || null
        });
    }
    if (id === "plaintext" || id === "text") return [];
    return codeLanguages[id] || [];
}

/** The Markdown tokens the editor paints. CSS variables keep the palette in one place. */
const markdownHighlightStyle = HighlightStyle.define([
    { tag: tags.heading1, color: "var(--md-heading)", fontWeight: "700", fontSize: "1.5em" },
    { tag: tags.heading2, color: "var(--md-heading)", fontWeight: "700", fontSize: "1.3em" },
    { tag: tags.heading3, color: "var(--md-heading)", fontWeight: "700", fontSize: "1.15em" },
    { tag: tags.heading4, color: "var(--md-heading)", fontWeight: "700" },
    { tag: tags.heading5, color: "var(--md-heading)", fontWeight: "700" },
    { tag: tags.heading6, color: "var(--md-heading)", fontWeight: "700" },
    { tag: tags.strong, fontWeight: "700" },
    { tag: tags.emphasis, fontStyle: "italic" },
    { tag: tags.strikethrough, textDecoration: "line-through" },
    { tag: tags.link, color: "var(--md-link)", textDecoration: "underline" },
    { tag: tags.url, color: "var(--md-url)" },
    { tag: tags.monospace, fontFamily: "var(--editor-code-font)", color: "var(--md-code)" },
    { tag: tags.quote, color: "var(--md-quote)", fontStyle: "italic" },
    { tag: tags.list, color: "var(--md-list)" },
    { tag: tags.meta, color: "var(--md-meta)" },
    { tag: tags.processingInstruction, color: "var(--md-meta)" },
    { tag: tags.contentSeparator, color: "var(--md-meta)" },
    { tag: tags.comment, color: "var(--code-comment)", fontStyle: "italic" },
    { tag: tags.keyword, color: "var(--code-keyword)" },
    { tag: tags.atom, color: "var(--code-atom)" },
    { tag: tags.bool, color: "var(--code-atom)" },
    { tag: tags.number, color: "var(--code-number)" },
    { tag: tags.string, color: "var(--code-string)" },
    { tag: tags.regexp, color: "var(--code-string)" },
    { tag: tags.typeName, color: "var(--code-type)" },
    { tag: tags.className, color: "var(--code-type)" },
    { tag: tags.propertyName, color: "var(--code-property)" },
    { tag: tags.variableName, color: "var(--code-variable)" },
    { tag: tags.operator, color: "var(--code-operator)" },
    { tag: tags.punctuation, color: "var(--md-meta)" }
]);

/**
 * Both decorations below are block decorations — a line decoration is one, and so is a block
 * widget — and CodeMirror only allows those from a state field. A ViewPlugin would throw
 * "Block decorations may not be specified via plugins" as soon as the document contained a
 * code block or an image.
 */
const blockDecorations = StateField.define({
    create(state) {
        return buildBlockDecorations(state);
    },
    update(value, transaction) {
        if (transaction.docChanged || transaction.effects.some(effect => effect.is(refreshImages))) {
            return buildBlockDecorations(transaction.state);
        }
        return value;
    },
    provide: field => EditorView.decorations.from(field)
});

class ImageWidget extends WidgetType {
    constructor(alt, source, blockedRemote = false) {
        super();
        this.alt = alt;
        this.source = source;
        this.blockedRemote = blockedRemote;
    }

    eq(other) {
        return other.alt === this.alt &&
            other.source === this.source &&
            other.blockedRemote === this.blockedRemote;
    }

    toDOM() {
        const wrap = document.createElement("div");
        wrap.className = "cm-image-block";
        if (!this.source) {
            wrap.classList.add("cm-image-missing");
            wrap.textContent = this.blockedRemote
                ? "网络图片未加载（可在设置中开启）"
                : (this.alt || "图片无法显示");
            return wrap;
        }
        const image = document.createElement("img");
        image.alt = this.alt;
        image.loading = "lazy";
        image.src = this.source;
        image.addEventListener("error", () => {
            wrap.classList.add("cm-image-missing");
            wrap.textContent = this.alt || "图片无法显示";
        });
        wrap.appendChild(image);
        if (this.alt) {
            const caption = document.createElement("div");
            caption.className = "cm-image-caption";
            caption.textContent = this.alt;
            wrap.appendChild(caption);
        }
        return wrap;
    }

    ignoreEvent() {
        return true;
    }
}

function buildBlockDecorations(state) {
    // Code and configuration are not Markdown: a `#` line is a comment, not a heading, and
    // `![...]` in a JavaScript string is not an image to render.
    if (currentLanguage !== "markdown") return Decoration.none;
    const text = state.doc.toString();
    const codeRanges = findCodeRanges(text);
    const codeLines = new Set();
    for (const [start, end] of codeRanges) {
        for (let number = start; number <= end; number++) {
            codeLines.add(number);
        }
    }

    const decorations = [];
    for (const number of codeLines) {
        decorations.push(
            Decoration.line({ class: "cm-code-line" })
                .range(state.doc.line(number + 1).from)
        );
    }

    const seenImageLines = new Set();
    const imagePattern = /!\[([^\]]*)\]\(\s*(?:<([^>]+)>|([^)\s]+))(?:\s+(?:"[^"]*"|'[^']*'|\([^)]*\)))?\s*\)/g;
    let match;
    while ((match = imagePattern.exec(text)) !== null) {
        const lineNumber = state.doc.lineAt(match.index).number - 1;
        if (codeLines.has(lineNumber) || seenImageLines.has(lineNumber)) continue;
        const url = (match[2] || match[3] || "").trim();
        if (!url) continue;
        seenImageLines.add(lineNumber);
        const line = state.doc.line(lineNumber + 1);
        const source = resolveImageUrl(url);
        const blockedRemote = /^https?:/i.test(url) && !source;
        decorations.push(
            Decoration.widget({
                widget: new ImageWidget(match[1], source, blockedRemote),
                block: true,
                side: 1
            }).range(line.to)
        );
    }
    return Decoration.set(decorations, true);
}

/** Fenced blocks as zero-based [start, end] line pairs, including their fence lines. */
function findCodeRanges(text) {
    const lines = text.split("\n");
    const ranges = [];
    let open = null;
    for (let index = 0; index < lines.length; index++) {
        const match = /^\s*(`{3,}|~{3,})/.exec(lines[index]);
        if (!match) continue;
        const marker = match[1];
        if (open === null) {
            open = { character: marker[0], length: marker.length, start: index };
        } else if (marker[0] === open.character && marker.length >= open.length) {
            ranges.push([open.start, index]);
            open = null;
        }
    }
    if (open !== null) ranges.push([open.start, lines.length - 1]);
    return ranges;
}

/**
 * Turns an image reference into a URL the WebView can fetch. Relative paths use the same SAF
 * virtual space the reader uses, so `./assets/pic.png` resolves beside the open document.
 * Remote URLs only resolve when the reader has opted into network images.
 */
function contentImageUrl(uri) {
    const bytes = new TextEncoder().encode(uri);
    let binary = "";
    for (const byte of bytes) binary += String.fromCharCode(byte);
    return "/__mdr_image/" + btoa(binary)
        .replace(/\+/g, "-")
        .replace(/\//g, "_")
        .replace(/=+$/, "");
}

function resolveImageUrl(url) {
    if (!url) return null;
    if (/^data:image\//i.test(url)) return url;
    if (/^content:/i.test(url)) return contentImageUrl(url);
    if (/^file:/i.test(url)) return contentImageUrl(url);
    if (/^(?:https?:)?\/\//i.test(url)) return allowNetworkImages ? url : null;
    if (!documentPath) return null;

    const base = documentPath.substring(0, documentPath.lastIndexOf("/") + 1);
    if (url.startsWith("/")) {
        const root = documentPath.split("/").slice(0, 3).join("/");
        return RESOURCE_PREFIX + root + url;
    }
    try {
        const resolved = new URL(url, "https://local" + base).pathname;
        return resolved.startsWith("/saf/") ? RESOURCE_PREFIX + resolved : null;
    } catch {
        return null;
    }
}

const themeCompartment = new Compartment();
const placeholderCompartment = new Compartment();
const languageCompartment = new Compartment();
const contentAttributesCompartment = new Compartment();

function contentAttributes(markdownMode) {
    return EditorView.contentAttributes.of(
        markdownMode
            ? { spellcheck: "true", autocapitalize: "sentences", autocorrect: "on" }
            : { spellcheck: "false", autocapitalize: "off", autocorrect: "off" }
    );
}

function editorTheme(dark) {
    return EditorView.theme({
        "&": {
            height: "100%",
            backgroundColor: "var(--editor-bg)",
            color: "var(--editor-fg)"
        },
        ".cm-scroller": {
            overflow: "auto",
            fontFamily: "var(--editor-font-family)",
            fontSize: "var(--editor-font-size)",
            lineHeight: "var(--editor-line-height)"
        },
        ".cm-content": {
            padding: "12px 16px 45%",
            caretColor: "var(--editor-caret)",
            minHeight: "100%"
        },
        ".cm-line": { padding: "0" },
        "&.cm-focused": { outline: "none" },
        ".cm-selectionBackground, ::selection": {
            backgroundColor: "var(--editor-selection) !important"
        },
        ".cm-activeLine": { backgroundColor: "var(--editor-active-line)" },
        ".cm-cursor, .cm-dropCursor": { borderLeftColor: "var(--editor-caret)" },
        ".cm-placeholder": { color: "var(--editor-placeholder)" },
        ".cm-code-line": {
            fontFamily: "var(--editor-code-font)",
            backgroundColor: "var(--editor-code-bg)",
            borderLeft: "3px solid var(--editor-code-border)",
            paddingLeft: "10px"
        },
        ".cm-image-block": {
            margin: "8px 0 12px",
            padding: "0",
            width: "100%",
            maxWidth: "100%",
            boxSizing: "border-box",
            borderRadius: "10px",
            backgroundColor: "var(--editor-image-bg)",
            textAlign: "center",
            overflow: "hidden"
        },
        ".cm-image-block img": {
            display: "block",
            width: "100%",
            maxWidth: "100%",
            height: "auto",
            margin: "0",
            borderRadius: "6px"
        },
        ".cm-image-caption": {
            marginTop: "6px",
            fontSize: "0.8em",
            color: "var(--editor-muted)"
        },
        ".cm-image-missing": {
            color: "var(--editor-muted)",
            fontSize: "0.85em",
            padding: "12px"
        }
    }, { dark });
}

function applyPalette(theme) {
    const palettes = {
        light: {
            bg: "#ffffff", fg: "#24292f", caret: "#24292f", selection: "#b6d7ff",
            activeLine: "#00000006", placeholder: "#8c959f", muted: "#6e7781",
            imageBg: "#f6f8fa", codeBg: "#f6f8fa", codeBorder: "#d0d7de",
            heading: "#1f2328", link: "#0969da", url: "#57606a", code: "#953800",
            quote: "#57606a", list: "#24292f", meta: "#6e7781",
            comment: "#6e7781", keyword: "#cf222e", atom: "#0550ae",
            number: "#0550ae", string: "#0a3069", type: "#8250df",
            property: "#0550ae", variable: "#24292f", operator: "#24292f"
        },
        dark: {
            bg: "#1f1f1f", fg: "#d4d4d4", caret: "#aeafad", selection: "#264f78",
            activeLine: "#ffffff08", placeholder: "#7a7a7a", muted: "#9a9a9a",
            imageBg: "#ffffff08", codeBg: "#2b2b2b", codeBorder: "#3f3f3f",
            heading: "#e8e8e8", link: "#4daafc", url: "#7f9fbf", code: "#ce9178",
            quote: "#9a9a9a", list: "#d4d4d4", meta: "#858585",
            comment: "#6a9955", keyword: "#569cd6", atom: "#4fc1ff",
            number: "#b5cea8", string: "#ce9178", type: "#4ec9b0",
            property: "#9cdcfe", variable: "#d4d4d4", operator: "#d4d4d4"
        },
        sepia: {
            bg: "#f4ecd8", fg: "#433422", caret: "#6f4520", selection: "#d9c49c",
            activeLine: "#a8895f12", placeholder: "#8d7b63", muted: "#7b664d",
            imageBg: "#eadfc8", codeBg: "#eadfc8", codeBorder: "#d6c7aa",
            heading: "#3c2d1c", link: "#8a5a2b", url: "#7b664d", code: "#9a4f22",
            quote: "#6f5b43", list: "#433422", meta: "#8d7b63",
            comment: "#7c8b6a", keyword: "#9a4f22", atom: "#6f4520",
            number: "#8a5a2b", string: "#7a4b23", type: "#6d5a86",
            property: "#6f4520", variable: "#433422", operator: "#6f4520"
        },
        amoled: {
            bg: "#000000", fg: "#d4d4d4", caret: "#d4d4d4", selection: "#264f78",
            activeLine: "#ffffff08", placeholder: "#777777", muted: "#9a9a9a",
            imageBg: "#0a0a0a", codeBg: "#0a0a0a", codeBorder: "#2a2a2a",
            heading: "#f0f0f0", link: "#4daafc", url: "#7f9fbf", code: "#ce9178",
            quote: "#9a9a9a", list: "#d4d4d4", meta: "#858585",
            comment: "#6a9955", keyword: "#569cd6", atom: "#4fc1ff",
            number: "#b5cea8", string: "#ce9178", type: "#4ec9b0",
            property: "#9cdcfe", variable: "#d4d4d4", operator: "#d4d4d4"
        }
    };
    const palette = palettes[theme] || palettes.light;
    const root = document.documentElement;
    root.style.setProperty("--editor-bg", palette.bg);
    root.style.setProperty("--editor-fg", palette.fg);
    root.style.setProperty("--editor-caret", palette.caret);
    root.style.setProperty("--editor-selection", palette.selection);
    root.style.setProperty("--editor-active-line", palette.activeLine);
    root.style.setProperty("--editor-placeholder", palette.placeholder);
    root.style.setProperty("--editor-muted", palette.muted);
    root.style.setProperty("--editor-image-bg", palette.imageBg);
    root.style.setProperty("--editor-code-bg", palette.codeBg);
    root.style.setProperty("--editor-code-border", palette.codeBorder);
    root.style.setProperty("--md-heading", palette.heading);
    root.style.setProperty("--md-link", palette.link);
    root.style.setProperty("--md-url", palette.url);
    root.style.setProperty("--md-code", palette.code);
    root.style.setProperty("--md-quote", palette.quote);
    root.style.setProperty("--md-list", palette.list);
    root.style.setProperty("--md-meta", palette.meta);
    root.style.setProperty("--code-comment", palette.comment);
    root.style.setProperty("--code-keyword", palette.keyword);
    root.style.setProperty("--code-atom", palette.atom);
    root.style.setProperty("--code-number", palette.number);
    root.style.setProperty("--code-string", palette.string);
    root.style.setProperty("--code-type", palette.type);
    root.style.setProperty("--code-property", palette.property);
    root.style.setProperty("--code-variable", palette.variable);
    root.style.setProperty("--code-operator", palette.operator);
    return theme === "dark" || theme === "amoled";
}

function customFontFace(family, url) {
    if (!url || !/^\/__mdr_fonts\/custom_(reading|code)\.ttf\?v=\d+$/.test(url)) return "";
    return `@font-face {
        font-family: "${family}";
        font-style: normal;
        font-weight: 400;
        font-display: swap;
        src: url("${url}");
    }
    @font-face {
        font-family: "${family}";
        font-style: normal;
        font-weight: 700;
        font-display: swap;
        src: url("${url}");
    }`;
}

function setTypography(settings) {
    const root = document.documentElement;
    root.style.setProperty("--editor-font-family", settings.fontFamily || "system-ui, sans-serif");
    root.style.setProperty("--editor-code-font", settings.codeFontFamily || "monospace");
    root.style.setProperty("--editor-font-size", `${settings.fontSize || 16}px`);
    root.style.setProperty("--editor-line-height", String(settings.lineHeight || 1.6));

    const faces = [
        customFontFace("Yansui Custom Reading", settings.customReadingFontUrl),
        customFontFace("Yansui Custom Code", settings.customCodeFontUrl)
    ].filter(Boolean).join("\n");
    let style = document.getElementById("editor-custom-fonts");
    if (faces) {
        style ??= document.createElement("style");
        style.id = "editor-custom-fonts";
        style.textContent = faces;
        if (!style.parentNode) document.head.appendChild(style);
    } else {
        style?.remove();
    }
    view.requestMeasure();
}

const extensions = [
    history(),
    drawSelection(),
    highlightActiveLine(),
    EditorView.lineWrapping,
    keymap.of([
        ...closeBracketsKeymap,
        ...defaultKeymap,
        ...searchKeymap,
        ...historyKeymap,
        indentWithTab
    ]),
    bracketMatching(),
    closeBrackets(),
    indentOnInput(),
    languageCompartment.of(languageSupport("markdown")),
    syntaxHighlighting(markdownHighlightStyle),
    placeholderCompartment.of(placeholder("开始写 Markdown…")),
    blockDecorations,
    themeCompartment.of(editorTheme(initialTheme === "dark" || initialTheme === "amoled")),
    contentAttributesCompartment.of(contentAttributes(true)),
    EditorState.phrases.of({
        "Find": "查找",
        "Replace": "替换",
        "next": "下一个",
        "previous": "上一个",
        "all": "全部",
        "match case": "区分大小写",
        "regexp": "正则",
        "by word": "全词匹配",
        "replace": "替换",
        "replace all": "全部替换",
        "close": "关闭",
        "current match": "当前匹配",
        "replaced $ matches": "已替换 $ 处",
        "replaced match on line $": "已替换第 $ 行的匹配",
        "on line": "行"
    }),
    EditorView.updateListener.of(update => {
        if (update.docChanged) scheduleChange();
    })
];

const view = new EditorView({
    state: EditorState.create({ doc: "", extensions }),
    parent: document.getElementById("editor")
});

applyPalette(initialTheme);

function scheduleChange() {
    if (suppressChange) return;
    clearTimeout(changeTimer);
    changeTimer = setTimeout(() => {
        // The bridge is a Binder transaction. A large document does not fit through it, so
        // the page reports "dirty" and Kotlin asks for the text in chunks when it needs it.
        if (view.state.doc.length > LARGE_DOCUMENT_CHARS) {
            bridge?.onDirty?.();
            return;
        }
        const selection = view.state.selection.main;
        bridge?.onChange(view.state.doc.toString(), selection.from, selection.to);
    }, 180);
}

function replaceDocument(text) {
    suppressChange = true;
    view.setState(EditorState.create({ doc: text, extensions }));
    suppressChange = false;
    clearTimeout(changeTimer);
}

function applyLanguage(language) {
    const next = String(language || "plaintext").toLowerCase();
    const changed = next !== currentLanguage;
    currentLanguage = next;
    view.dispatch({
        effects: [
            languageCompartment.reconfigure(languageSupport(next)),
            contentAttributesCompartment.reconfigure(contentAttributes(next === "markdown")),
            ...(changed ? [refreshImages.of(null)] : [])
        ]
    });
}

function wrapSelection(prefix, suffix) {
    const selection = view.state.selection.main;
    const text = view.state.doc.toString();
    if (selection.empty) {
        view.dispatch({
            changes: { from: selection.from, insert: prefix + suffix },
            selection: { anchor: selection.from + prefix.length }
        });
    } else {
        const selected = text.slice(selection.from, selection.to);
        view.dispatch({
            changes: { from: selection.from, to: selection.to, insert: prefix + selected + suffix },
            selection: {
                anchor: selection.from + prefix.length,
                head: selection.to + prefix.length
            }
        });
    }
    view.focus();
}

function insertLinePrefix(prefix) {
    const selection = view.state.selection.main;
    const text = view.state.doc.toString();
    const lineStart = text.lastIndexOf("\n", selection.from - 1) + 1;
    view.dispatch({
        changes: { from: lineStart, insert: prefix },
        selection: {
            anchor: selection.from + prefix.length,
            head: selection.to + prefix.length
        }
    });
    view.focus();
}

function insertAtCursor(insertion) {
    const selection = view.state.selection.main;
    view.dispatch({
        changes: { from: selection.from, insert: insertion },
        selection: { anchor: selection.from + insertion.length }
    });
    view.focus();
}

function applyFormat(action) {
    switch (action) {
        case "Bold": wrapSelection("**", "**"); break;
        case "Italic": wrapSelection("*", "*"); break;
        case "Strikethrough": wrapSelection("~~", "~~"); break;
        case "Heading1": insertLinePrefix("# "); break;
        case "Heading2": insertLinePrefix("## "); break;
        case "Heading3": insertLinePrefix("### "); break;
        case "Bullet": insertLinePrefix("- "); break;
        case "Numbered": insertLinePrefix("1. "); break;
        case "HorizontalRule": insertAtCursor("\n\n---\n\n"); break;
        case "InlineCode": wrapSelection("`", "`"); break;
        case "CodeBlock": wrapSelection("\n```\n", "\n```\n"); break;
        case "Blockquote": insertLinePrefix("> "); break;
        case "Link": wrapSelection("[", "](url)"); break;
        default: break;
    }
}

function applySettings(settings) {
    currentSettings = settings;
    const networkChanged = allowNetworkImages !== Boolean(settings.allowNetworkImages);
    allowNetworkImages = Boolean(settings.allowNetworkImages);
    const theme = settings.theme || (settings.dark ? "dark" : "light");
    const dark = applyPalette(theme);
    view.dispatch({
        effects: [
            themeCompartment.reconfigure(editorTheme(dark)),
            placeholderCompartment.reconfigure(
                placeholder(settings.placeholder || "开始写 Markdown…")
            ),
            ...(networkChanged ? [refreshImages.of(null)] : [])
        ]
    });
    setTypography(settings);
}

window.__yansuiEditor = {
    ready: true,
    setDocument(json) {
        const payload = typeof json === "string" ? JSON.parse(json) : json;
        documentPath = payload.path || null;
        replaceDocument(String(payload.text ?? ""));
        applyLanguage(payload.language || "markdown");
        // setState builds a fresh state, which would otherwise drop the theme and placeholder
        // compartments configured before the document arrived.
        if (currentSettings) applySettings(currentSettings);
    },
    /**
     * The large-document path: the text is fetched from the host rather than carried in the
     * bridge call. `setDocument` remains for small documents and for tests.
     */
    async setDocumentUrl(json) {
        const payload = typeof json === "string" ? JSON.parse(json) : json;
        const request = ++documentRequest;
        try {
            const response = await fetch(payload.url, { cache: "no-store" });
            if (!response.ok) throw new Error(`document fetch failed: ${response.status}`);
            const text = await response.text();
            if (request !== documentRequest) return;
            documentPath = payload.path || null;
            replaceDocument(text);
            applyLanguage(payload.language || "plaintext");
            if (currentSettings) applySettings(currentSettings);
        } catch (error) {
            if (request === documentRequest) {
                console.error("[editor] could not load the document text", error);
            }
        }
    },
    getText() {
        return view.state.doc.toString();
    },
    getTextLength() {
        return view.state.doc.length;
    },
    getTextChunk(from, to) {
        const start = Math.max(0, Math.min(Number(from) || 0, view.state.doc.length));
        const end = Math.max(start, Math.min(Number(to) || start, view.state.doc.length));
        return view.state.doc.sliceString(start, end);
    },
    setSettings(json) {
        const settings = typeof json === "string" ? JSON.parse(json) : json;
        applySettings(settings);
    },
    applyFormat,
    insertImage(json) {
        const payload = typeof json === "string" ? JSON.parse(json) : json;
        const alt = String(payload.alt ?? "").replace(/]/g, "\\]");
        const url = String(payload.url ?? "");
        if (!url) return;
        const markdown = `![${alt}](${url})`;
        const selection = view.state.selection.main;
        view.dispatch({
            changes: { from: selection.from, to: selection.to, insert: markdown },
            selection: { anchor: selection.from + markdown.length }
        });
        view.focus();
    },
    setSearch(json) {
        const payload = typeof json === "string" ? JSON.parse(json) : json;
        setSearchQuery(view, new SearchQuery({
            search: String(payload.query ?? ""),
            caseSensitive: Boolean(payload.caseSensitive),
            regexp: Boolean(payload.regexp),
            replace: String(payload.replace ?? "")
        }));
        view.focus();
    },
    searchNext() {
        findNext(view);
        view.focus();
    },
    searchPrevious() {
        findPrevious(view);
        view.focus();
    },
    replaceNext() {
        replaceNextMatch(view);
        view.focus();
    },
    replaceAll() {
        replaceAllMatches(view);
        view.focus();
    },
    clearSearch() {
        setSearchQuery(view, new SearchQuery({ search: "" }));
        view.focus();
    },
    undo() {
        undo(view);
        view.focus();
    },
    redo() {
        redo(view);
        view.focus();
    },
    debug() {
        return {
            ranges: view.visibleRanges,
            decorations: view.state.field(blockDecorations).size
        };
    },
    focus() {
        view.focus();
    }
};

bridge?.ready?.();
