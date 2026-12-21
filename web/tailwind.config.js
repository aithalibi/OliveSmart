/** @type {import('tailwindcss').Config} */
export default {
  content: ['./index.html', './src/**/*.{ts,tsx}'],
  theme: {
    extend: {
      colors: {
        olive: {
          50: '#f7f8ec',
          100: '#eef0d6',
          200: '#dde2b1',
          300: '#c4ce83',
          400: '#aab95b',
          500: '#8b9c3c',
          600: '#6d7c2c',
          700: '#536026',
          800: '#444e24',
          900: '#3b4322',
          950: '#1f2410',
        },
      },
    },
  },
  plugins: [],
}
