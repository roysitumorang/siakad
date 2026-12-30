-- how many credits (SKS) a student may take, by the grade point average of the semester before (IPS)
CREATE TABLE credit_limits (
    minimum_gpa numeric(3, 2) NOT NULL PRIMARY KEY
    , maximum_credits integer NOT NULL
    , CONSTRAINT credit_limits_minimum_gpa_check CHECK (minimum_gpa BETWEEN 0 AND 4)
    , CONSTRAINT credit_limits_maximum_credits_check CHECK (maximum_credits BETWEEN 1 AND 30)
);

INSERT INTO credit_limits (minimum_gpa, maximum_credits) VALUES
    (3.00, 24), (2.50, 21), (2.00, 18), (1.50, 15), (0.00, 12);
