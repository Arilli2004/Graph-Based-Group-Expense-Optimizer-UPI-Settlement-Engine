import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import App from "../App";
import { BalanceCard } from "../components/dashboard/BalanceCard";
import { CycleHighlight } from "../components/graph/CycleHighlight";
import { formatPaise } from "../utils/format";
import { Wallet } from "lucide-react";

describe("SplitGraph V2 Frontend", () => {
  it("formats integer paise to INR string accurately", () => {
    expect(formatPaise(10000)).toBe("₹100.00");
    expect(formatPaise(25050)).toBe("₹250.50");
    expect(formatPaise(75)).toBe("₹0.75");
  });

  it("renders landing page and navigation links", () => {
    render(<App />);
    expect(screen.getByText(/Simplify complex group debts into the minimum UPI transfers/i)).toBeInTheDocument();
    expect(screen.getByText(/Preloaded Demo: Hostel Room 304/i)).toBeInTheDocument();
  });

  it("renders BalanceCard and CycleHighlight components", () => {
    render(
      <div>
        <BalanceCard label="My Net Balance" value="₹400.00" subtitle="Creditor" icon={Wallet} tone="success" />
        <CycleHighlight
          cycles={[
            {
              cycleNodeIds: [1, 2, 3, 1],
              cycleNodeNames: ["Rahul", "Karthik", "Ananya", "Rahul"],
              cyclePath: "Rahul -> Karthik -> Ananya -> Rahul",
              bottleneckAmount: 300,
            },
          ]}
        />
      </div>
    );

    expect(screen.getByText("₹400.00")).toBeInTheDocument();
    expect(screen.getByText("Rahul -> Karthik -> Ananya -> Rahul")).toBeInTheDocument();
  });
});
