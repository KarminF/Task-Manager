import type { CallToolResult } from "@modelcontextprotocol/sdk/types.js";

/** Runs a tool body and turns its value or error into an MCP tool result. */
export async function toolResult(summary: (value: any) => string, run: () => Promise<unknown>): Promise<CallToolResult> {
  try {
    const value = await run();
    return { content: [{ type: "text", text: `${summary(value)}\n\n${JSON.stringify(value, null, 2)}` }] };
  } catch (error) {
    // Errors are returned, not thrown, so the model can read them and correct its next call.
    return { isError: true, content: [{ type: "text", text: error instanceof Error ? error.message : String(error) }] };
  }
}
