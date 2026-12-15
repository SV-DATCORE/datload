import daisyui from "daisyui";

/** @type {import('tailwindcss').Config} */
export default {
  content: [
    "./src/**/*.{js,ts,jsx,tsx}",
  ],
  theme: {
    extend: {
      container:{
        center:true,
      }
    },
  },
  plugins: [
    daisyui
  ],
  daisyui: {
    logs: false,
    themes: [
      {
        datload: {
          "color-scheme": "dark",
          "primary": "#AFA9EC",
          "primary-content": "#1E1B3A",
          "secondary": "#4F45AE",
          "accent": "#AFA9EC",
          "neutral": "#2A2650",
          "base-100": "#17152B",
          "base-200": "#1E1B3A",
          "base-300": "#2A2650",
          "base-content": "#EDEBFB",
          "info": "#93C5FD",
          "success": "#86EFAC",
          "warning": "#FCD34D",
          "error": "#FCA5A5",
        },
      },
    ],
  },
}

