package academy.dealradar.report;

import java.util.List;

public record RunReport(String generatedAt, List<ProductReport> products, String status) {

    public RunReport {
        products = List.copyOf(products);
    }
}
