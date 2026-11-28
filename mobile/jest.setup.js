/* global jest */
/* Global Jest setup: native modules that have no JavaScript implementation get official mocks. */
jest.mock('@react-native-community/netinfo', () =>
  require('@react-native-community/netinfo/jest/netinfo-mock.js'),
);
