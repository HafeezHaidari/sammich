// Without a layout, jsdom has nothing to scroll and leaves this out.
Element.prototype.scrollIntoView = () => {};
