module.exports = {
  root: true,
  env: { browser: true, es2021: true, node: true },
  extends: [
    'eslint:recommended',
    'plugin:vue/vue3-recommended',
    'plugin:@typescript-eslint/recommended',
    'prettier'
  ],
  parser: 'vue-eslint-parser',
  parserOptions: {
    parser: '@typescript-eslint/parser',
    ecmaVersion: 'latest',
    sourceType: 'module'
  },
  plugins: ['@typescript-eslint'],
  rules: {
    '@typescript-eslint/no-explicit-any': 'error',
    'vue/multi-word-component-names': 'off'
  },
  overrides: [
    {
      // bpmn-js moddle 业务对象是可变实例，属性面板按既有约定直接读写 bo 属性；
      // `tick.value` 为 Vue 响应式依赖收集惯用写法，均属设计器属性面板的既有模式。
      files: ['src/views/DesignerV2/components/properties/*.vue'],
      rules: {
        'vue/no-mutating-props': 'off',
        '@typescript-eslint/no-unused-expressions': 'off'
      }
    }
  ]
}
