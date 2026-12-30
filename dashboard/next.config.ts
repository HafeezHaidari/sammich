import type { NextConfig } from "next";

const nextConfig: NextConfig = {
  // Only static files. Spring Boot serves them on the same origin as the API.
  output: "export",
  reactStrictMode: true,
};

export default nextConfig;
