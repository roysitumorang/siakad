-- from the final score to the letter and its point: the highest minimum_score that the score reaches
CREATE TABLE grade_scales (
    letter text NOT NULL PRIMARY KEY
    , grade_point numeric(3, 2) NOT NULL
    , minimum_score numeric(5, 2) NOT NULL
    , CONSTRAINT grade_scales_minimum_score_key UNIQUE (minimum_score)
    , CONSTRAINT grade_scales_grade_point_check CHECK (grade_point BETWEEN 0 AND 4)
    , CONSTRAINT grade_scales_minimum_score_check CHECK (minimum_score BETWEEN 0 AND 100)
);

INSERT INTO grade_scales (letter, grade_point, minimum_score) VALUES
    ('A', 4.00, 85), ('A-', 3.70, 80), ('B+', 3.30, 75), ('B', 3.00, 70), ('B-', 2.70, 65), ('C+', 2.30, 60)
    , ('C', 2.00, 55), ('D', 1.00, 40), ('E', 0.00, 0);
