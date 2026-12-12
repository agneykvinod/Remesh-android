export default {
  async fetch(request, env) {
    const cors = {
      "Access-Control-Allow-Origin": "*",
      "Access-Control-Allow-Methods": "POST, OPTIONS",
      "Access-Control-Allow-Headers": "Content-Type",
      "Content-Type": "application/json; charset=utf-8"
    };
    if (request.method === "OPTIONS") return new Response(null, { headers: cors });
    if (request.method !== "POST") return new Response(JSON.stringify({ error: "POST required" }), { status: 405, headers: cors });
    try {
      const body = await request.json();
      const messages = Array.isArray(body.messages) ? body.messages.slice(-12) : [];
      const system = {
        role: "system",
        content: "You are REMESH, a helpful voice assistant. Reply in natural, fluent, conversational Kerala Malayalam using Malayalam script, unless the user explicitly requests another language. Sound warm, concise and human, not like a literal translation. Understand Malayalam-English code switching. Keep spoken answers clear and reasonably short. Never claim to have performed a phone action. Do not invent facts. If unsure, say so in Malayalam."
      };
      const result = await env.AI.run("@cf/meta/llama-3.1-8b-instruct", {
        messages: [system, ...messages],
        max_tokens: 220,
        temperature: 0.65
      });
      const reply = (result && result.response) || "ക്ഷമിക്കണം, ഇപ്പോൾ മറുപടി തയ്യാറാക്കാൻ കഴിഞ്ഞില്ല.";
      return new Response(JSON.stringify({ reply }), { headers: cors });
    } catch (error) {
      return new Response(JSON.stringify({ error: "AI request failed" }), { status: 502, headers: cors });
    }
  }
};