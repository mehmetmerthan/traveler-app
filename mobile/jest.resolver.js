/**
 * Jest resolver: React Native's preset resolver, wrapped by Reanimated's resolver. Reanimated and
 * Worklets ship native-only variants of some files; their resolver makes Jest pick the
 * JavaScript implementations instead (see their "Testing with Jest" documentation).
 */
const reactNativeResolver = require('@react-native/jest-preset/jest/resolver');
const reanimatedResolver = require('react-native-reanimated/jest/resolver');

module.exports = (request, options) => {
  const original = options.defaultResolver;
  return reanimatedResolver(request, {
    ...options,
    defaultResolver: (path, inner) =>
      reactNativeResolver(path, { ...inner, defaultResolver: original }),
  });
};
