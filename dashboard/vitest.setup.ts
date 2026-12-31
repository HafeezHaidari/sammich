// Without a layout, jsdom has nothing to scroll and leaves this out.
Element.prototype.scrollIntoView = () => {};
// Nor does it load fonts.
Object.defineProperty(document, "fonts", { value: { status: "loaded" } });
