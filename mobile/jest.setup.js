/* global jest */
/* Global Jest setup: native modules that have no JavaScript implementation get official mocks. */
jest.mock('@react-native-community/netinfo', () =>
  require('@react-native-community/netinfo/jest/netinfo-mock.js'),
);

jest.mock('@react-native-async-storage/async-storage', () =>
  require('@react-native-async-storage/async-storage/jest/async-storage-mock'),
);

// Importing the notifications module logs an Expo Go warning under Jest; no test needs its natives.
jest.mock('expo-notifications', () => ({}));

// The native map view has no JavaScript implementation: every test gets a plain view and marker.
// The marker renders its custom content and passes `onPress` on, so tests press what the user
// sees. `__mapApi` exposes the props of the last map and the imperative calls for tests.
jest.mock('react-native-maps', () => {
  const React = require('react');
  const { View } = require('react-native');
  const mapApi = { props: null, animateToRegion: jest.fn() };
  const MapView = (props) => {
    mapApi.props = props;
    React.useImperativeHandle(props.ref, () => ({ animateToRegion: mapApi.animateToRegion }), []);
    return React.createElement(View, { testID: 'native-map' }, props.children);
  };
  const Marker = (props) =>
    React.createElement(
      View,
      { testID: 'native-map-marker', onPress: props.onPress },
      props.children,
    );
  return {
    __esModule: true,
    default: MapView,
    Marker,
    PROVIDER_GOOGLE: 'google',
    __mapApi: mapApi,
  };
});

// Gesture Handler has no native module under Jest: the library's own mock makes gestures inert.
require('react-native-gesture-handler/jestSetup');

// The real binding installer asks the worklets library for its UI runtime, which does not exist
// under Jest (it reports "not supported on web") and throws from a microtask after the test ran.
jest.mock(
  'react-native-gesture-handler/lib/module/handlers/gestures/installUIRuntimeBindings',
  () => ({
    installUIRuntimeBindings: () => undefined,
  }),
);
