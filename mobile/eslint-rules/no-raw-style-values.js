'use strict';

/**
 * Design-system guard (DESIGN_SYSTEM sections 2, 5.3 and 6.5; ARCHITECTURE 4.2): outside
 * src/ui/theme, styles must come from theme tokens. Values are inspected through conditional
 * (a ? b : c) and logical (a && b) expressions and no-expression template literals. Reported:
 *   - color literals: hex, rgb()/rgba()/hsl()/hsla() anywhere, and named colors used as the
 *     value of a *color style property or JSX prop;
 *   - raw non-zero numbers (including literal arithmetic such as 8 * 2) for fontSize,
 *     lineHeight, letterSpacing, margin*, padding*, gap, rowGap, columnGap, border*Width and
 *     *Radius style properties and JSX props of the same names, and for a numeric JSX
 *     size={24} prop;
 *   - any literal value of fontFamily and fontWeight (use textStyles variants).
 * Allowed: 0, token references (spacing.md), values computed from tokens (spacing.md * 2),
 * the color keyword "transparent" and string size props (size="md"). Dimensions such as
 * width/height are intentionally not covered.
 */

const NAMED_COLORS = new Set(
  (
    'aliceblue antiquewhite aqua aquamarine azure beige bisque black blanchedalmond blue ' +
    'blueviolet brown burlywood cadetblue chartreuse chocolate coral cornflowerblue cornsilk ' +
    'crimson cyan darkblue darkcyan darkgoldenrod darkgray darkgreen darkgrey darkkhaki ' +
    'darkmagenta darkolivegreen darkorange darkorchid darkred darksalmon darkseagreen ' +
    'darkslateblue darkslategray darkslategrey darkturquoise darkviolet deeppink deepskyblue ' +
    'dimgray dimgrey dodgerblue firebrick floralwhite forestgreen fuchsia gainsboro ghostwhite ' +
    'gold goldenrod gray green greenyellow grey honeydew hotpink indianred indigo ivory khaki ' +
    'lavender lavenderblush lawngreen lemonchiffon lightblue lightcoral lightcyan ' +
    'lightgoldenrodyellow lightgray lightgreen lightgrey lightpink lightsalmon lightseagreen ' +
    'lightskyblue lightslategray lightslategrey lightsteelblue lightyellow lime limegreen linen ' +
    'magenta maroon mediumaquamarine mediumblue mediumorchid mediumpurple mediumseagreen ' +
    'mediumslateblue mediumspringgreen mediumturquoise mediumvioletred midnightblue mintcream ' +
    'mistyrose moccasin navajowhite navy oldlace olive olivedrab orange orangered orchid ' +
    'palegoldenrod palegreen paleturquoise palevioletred papayawhip peachpuff peru pink plum ' +
    'powderblue purple rebeccapurple red rosybrown royalblue saddlebrown salmon sandybrown ' +
    'seagreen seashell sienna silver skyblue slateblue slategray slategrey snow springgreen ' +
    'steelblue tan teal thistle tomato turquoise violet wheat white whitesmoke yellow ' +
    'yellowgreen'
  ).split(' '),
);

const COLOR_FUNCTION = /^\s*(rgb|rgba|hsl|hsla|hwb|lab|lch|oklab|oklch)\(/i;
const HEX_COLOR = /^\s*#([0-9a-f]{3,4}|[0-9a-f]{6}|[0-9a-f]{8})\s*$/i;

/** Style keys whose raw non-zero numbers are reported (also checked as JSX attribute names). */
const NUMERIC_KEYS = [
  /^fontSize$/,
  /^lineHeight$/,
  /^letterSpacing$/,
  /^gap$/,
  /^rowGap$/,
  /^columnGap$/,
  /^(margin|padding)(Top|Bottom|Left|Right|Horizontal|Vertical|Start|End|Block|Inline)?$/,
  /^border(Top|Bottom|Left|Right|Start|End)?Width$/,
  /Radius$/,
];

/** Style keys that feature code never sets: any literal value is reported. */
const TYPEFACE_KEYS = /^(fontFamily|fontWeight)$/;

function keyName(property) {
  if (property.computed) return null;
  if (property.key.type === 'Identifier') return property.key.name;
  if (property.key.type === 'Literal' && typeof property.key.value === 'string') {
    return property.key.value;
  }
  return null;
}

function isRawColorString(value) {
  return typeof value === 'string' && (HEX_COLOR.test(value) || COLOR_FUNCTION.test(value));
}

function isNamedColor(value) {
  return typeof value === 'string' && NAMED_COLORS.has(value.trim().toLowerCase());
}

/** String value of a string Literal or a TemplateLiteral without expressions, else null. */
function stringValue(node) {
  if (node.type === 'Literal' && typeof node.value === 'string') return node.value;
  if (node.type === 'TemplateLiteral' && node.expressions.length === 0) {
    return node.quasis[0].value.cooked;
  }
  return null;
}

/**
 * Strips wrappers that do not change the value: TypeScript `as`, `satisfies`, non-null (x!)
 * and angle-bracket assertions, and parentheses when the parser exposes them as nodes.
 */
function unwrap(node) {
  let current = node;
  while (
    current.type === 'TSAsExpression' ||
    current.type === 'TSSatisfiesExpression' ||
    current.type === 'TSNonNullExpression' ||
    current.type === 'TSTypeAssertion' ||
    current.type === 'ParenthesizedExpression'
  ) {
    current = current.expression;
  }
  return current;
}

/**
 * The expressions a style value can resolve to: the value itself, or the branches of a
 * conditional (a ? b : c) and logical (a && b, a || b, a ?? b) expression.
 */
function leaves(rawNode) {
  const node = unwrap(rawNode);
  if (node.type === 'ConditionalExpression') {
    return [...leaves(node.consequent), ...leaves(node.alternate)];
  }
  if (node.type === 'LogicalExpression') return [...leaves(node.left), ...leaves(node.right)];
  return [node];
}

/**
 * Evaluates an expression made only of number literals (5, -5, 4 + 4, 8 * 2). Returns null
 * when any operand is not a literal, so computed token values (spacing.md * 2) are allowed.
 */
function pureNumber(rawNode) {
  const node = unwrap(rawNode);
  if (node.type === 'Literal') return typeof node.value === 'number' ? node.value : null;
  if (node.type === 'UnaryExpression' && (node.operator === '-' || node.operator === '+')) {
    const value = pureNumber(node.argument);
    return value === null ? null : node.operator === '-' ? -value : value;
  }
  if (node.type === 'BinaryExpression') {
    const left = pureNumber(node.left);
    const right = pureNumber(node.right);
    if (left === null || right === null) return null;
    switch (node.operator) {
      case '+':
        return left + right;
      case '-':
        return left - right;
      case '*':
        return left * right;
      case '/':
        return left / right;
      default:
        return null;
    }
  }
  return null;
}

/** @type {import('eslint').Rule.RuleModule} */
module.exports = {
  meta: {
    type: 'problem',
    docs: {
      description: 'Disallow raw color, font and spacing values outside the theme folder',
    },
    schema: [],
    messages: {
      rawColor:
        'Raw color "{{value}}". Use a color token from useTheme().colors (DESIGN_SYSTEM section 4).',
      rawNumber:
        'Raw number {{value}} for "{{key}}". Use a token from useTheme() (spacing, radii, borderWidths, sizes or textStyles).',
      rawTypeface:
        'Do not set "{{key}}". Use a textStyles variant from useTheme() (DESIGN_SYSTEM section 5).',
    },
  },
  create(context) {
    function reportColor(node, value) {
      context.report({ node, messageId: 'rawColor', data: { value: String(value) } });
    }

    function checkNumeric(valueNode, key) {
      for (const leaf of leaves(valueNode)) {
        const number = pureNumber(leaf);
        if (number !== null && number !== 0) {
          context.report({
            node: leaf,
            messageId: 'rawNumber',
            data: { value: String(number), key },
          });
        }
      }
    }

    function checkNamedColor(valueNode) {
      for (const leaf of leaves(valueNode)) {
        const value = stringValue(leaf);
        if (value !== null && isNamedColor(value)) reportColor(leaf, value);
      }
    }

    function checkTypeface(valueNode, key) {
      for (const leaf of leaves(valueNode)) {
        const isLiteral =
          (leaf.type === 'Literal' &&
            (typeof leaf.value === 'string' || typeof leaf.value === 'number')) ||
          stringValue(leaf) !== null;
        if (isLiteral) context.report({ node: leaf, messageId: 'rawTypeface', data: { key } });
      }
    }

    return {
      Literal(node) {
        if (isRawColorString(node.value)) reportColor(node, node.value);
      },
      TemplateLiteral(node) {
        const value = stringValue(node);
        if (value !== null && isRawColorString(value)) reportColor(node, value);
      },
      Property(node) {
        const key = keyName(node);
        if (key === null) return;
        if (/color$/i.test(key)) checkNamedColor(node.value);
        else if (TYPEFACE_KEYS.test(key)) checkTypeface(node.value, key);
        else if (NUMERIC_KEYS.some((pattern) => pattern.test(key))) checkNumeric(node.value, key);
      },
      JSXAttribute(node) {
        if (node.name.type !== 'JSXIdentifier' || !node.value) return;
        const name = node.name.name;
        const value =
          node.value.type === 'JSXExpressionContainer' ? node.value.expression : node.value;
        if (value.type === 'JSXEmptyExpression') return;
        if (/color$/i.test(name)) checkNamedColor(value);
        // Numeric `size={24}` (icons, avatars, spinners) must use sizes.* tokens; string
        // sizes such as size="md" are component variants and stay allowed.
        else if (name === 'size' || NUMERIC_KEYS.some((pattern) => pattern.test(name))) {
          checkNumeric(value, name);
        }
      },
    };
  },
};
