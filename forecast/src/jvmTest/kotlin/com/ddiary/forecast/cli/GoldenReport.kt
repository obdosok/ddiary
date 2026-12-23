package com.ddiary.forecast.cli

/**
 * The report of the six-day synthetic run (isf 50, carb factor 4, 2 test days) as it was before the curve flags,
 * with meal absorption version 3 (T08.36, spec 0011 Behavior 14) and the forecast start of T09.19.
 */
internal val GOLDEN_REPORT_BODY: String = """
Cases: built 576, skipped origins 0, train 384, test 192
Days: train 4.0, test 2.0

== Test set, population band
Evaluated 192, skipped 0
[ALL]
  30 min: n=191 bias=16.9 mae=21.1 rmse=31.1 p10=-8.7 p90=57.4 baselineRmse=11.4 betterThanBaseline=false bandCoverage=70.7 %
  60 min: n=189 bias=47.7 mae=58.8 rmse=86.5 p10=-22.4 p90=159.8 baselineRmse=22.6 betterThanBaseline=false bandCoverage=66.1 %
  90 min: n=187 bias=80.4 mae=98.6 rmse=144.3 p10=-36.7 p90=269.1 baselineRmse=33.2 betterThanBaseline=false bandCoverage=64.7 %
  120 min: n=185 bias=114.7 mae=139.9 rmse=204.1 p10=-48.8 p90=384.3 baselineRmse=43.1 betterThanBaseline=false bandCoverage=64.3 %
  150 min: n=183 bias=143.8 mae=175.8 rmse=252.9 p10=-59.8 p90=439.0 baselineRmse=52.1 betterThanBaseline=false bandCoverage=51.4 %
  180 min: n=181 bias=156.9 mae=195.4 rmse=273.9 p10=-75.8 p90=483.9 baselineRmse=60.0 betterThanBaseline=false bandCoverage=50.3 %
  210 min: n=179 bias=162.7 mae=206.9 rmse=283.5 p10=-84.7 p90=494.0 baselineRmse=66.4 betterThanBaseline=false bandCoverage=49.2 %
  240 min: n=177 bias=165.5 mae=214.1 rmse=288.2 p10=-90.8 p90=494.0 baselineRmse=71.3 betterThanBaseline=false bandCoverage=48.0 %
[SLOW]
  30 min: n=34 bias=39.0 mae=39.0 rmse=41.5 p10=19.6 p90=52.1 baselineRmse=12.1 betterThanBaseline=false bandCoverage=29.4 %
  60 min: n=34 bias=113.3 mae=113.3 rmse=118.5 p10=62.9 p90=143.6 baselineRmse=23.4 betterThanBaseline=false bandCoverage=5.9 %
  90 min: n=34 bias=194.4 mae=194.4 rmse=201.5 p10=115.9 p90=239.9 baselineRmse=33.8 betterThanBaseline=false bandCoverage=0.0 %
  120 min: n=34 bias=281.0 mae=281.0 rmse=289.2 p10=178.1 p90=346.3 baselineRmse=42.7 betterThanBaseline=false bandCoverage=0.0 %
  150 min: n=34 bias=364.9 mae=364.9 rmse=372.1 p10=251.2 p90=424.5 baselineRmse=50.4 betterThanBaseline=false bandCoverage=0.0 %
  180 min: n=34 bias=423.9 mae=423.9 rmse=428.5 p10=333.9 p90=486.1 baselineRmse=56.7 betterThanBaseline=false bandCoverage=0.0 %
  210 min: n=34 bias=446.2 mae=446.2 rmse=448.4 p10=410.3 p90=503.5 baselineRmse=61.7 betterThanBaseline=false bandCoverage=0.0 %
  240 min: n=34 bias=451.3 mae=451.3 rmse=452.5 p10=411.6 p90=498.2 baselineRmse=65.6 betterThanBaseline=false bandCoverage=0.0 %
[FAST]
[NO_MEAL]
  30 min: n=157 bias=12.2 mae=17.2 rmse=28.4 p10=-9.3 p90=61.0 baselineRmse=11.3 betterThanBaseline=false bandCoverage=79.6 %
  60 min: n=155 bias=33.3 mae=46.9 rmse=77.7 p10=-24.3 p90=169.4 baselineRmse=22.4 betterThanBaseline=false bandCoverage=79.4 %
  90 min: n=153 bias=55.0 mae=77.3 rmse=128.1 p10=-38.3 p90=283.8 baselineRmse=33.1 betterThanBaseline=false bandCoverage=79.1 %
  120 min: n=151 bias=77.3 mae=108.2 rmse=179.4 p10=-51.6 p90=395.4 baselineRmse=43.2 betterThanBaseline=false bandCoverage=78.8 %
  150 min: n=149 bias=93.4 mae=132.7 rmse=216.7 p10=-64.9 p90=456.6 baselineRmse=52.5 betterThanBaseline=false bandCoverage=63.1 %
  180 min: n=147 bias=95.1 mae=142.5 rmse=223.4 p10=-75.9 p90=474.2 baselineRmse=60.7 betterThanBaseline=false bandCoverage=61.9 %
  210 min: n=145 bias=96.2 mae=150.8 rmse=228.2 p10=-85.0 p90=483.8 baselineRmse=67.5 betterThanBaseline=false bandCoverage=60.7 %
  240 min: n=143 bias=97.5 mae=157.7 rmse=232.6 p10=-91.3 p90=485.4 baselineRmse=72.5 betterThanBaseline=false bandCoverage=59.4 %
Predictive low, bound 70 mg/dL
Events 0, detected 0, recall n/a
Alerts 0, false alerts 0, per day 0.00
Meets release gate: false

== Personal band from the train set
band-personal v1
  0 min: low 0.0, high 0.0
  30 min: low -63.2, high 8.7
  60 min: low -172.7, high 22.4
  90 min: low -282.7, high 36.7
  120 min: low -391.7, high 48.8
  150 min: low -477.2, high 59.8
  180 min: low -494.0, high 70.4
  210 min: low -498.2, high 79.0
  240 min: low -500.0, high 84.7

== Test set, personal band (out of sample)
Evaluated 192, skipped 0
[ALL]
  30 min: n=191 bias=16.9 mae=21.1 rmse=31.1 p10=-8.7 p90=57.4 baselineRmse=11.4 betterThanBaseline=false bandCoverage=82.7 %
  60 min: n=189 bias=47.7 mae=58.8 rmse=86.5 p10=-22.4 p90=159.8 baselineRmse=22.6 betterThanBaseline=false bandCoverage=82.5 %
  90 min: n=187 bias=80.4 mae=98.6 rmse=144.3 p10=-36.7 p90=269.1 baselineRmse=33.2 betterThanBaseline=false bandCoverage=81.8 %
  120 min: n=185 bias=114.7 mae=139.9 rmse=204.1 p10=-48.8 p90=384.3 baselineRmse=43.1 betterThanBaseline=false bandCoverage=81.6 %
  150 min: n=183 bias=143.8 mae=175.8 rmse=252.9 p10=-59.8 p90=439.0 baselineRmse=52.1 betterThanBaseline=false bandCoverage=83.1 %
  180 min: n=181 bias=156.9 mae=195.4 rmse=273.9 p10=-75.8 p90=483.9 baselineRmse=60.0 betterThanBaseline=false bandCoverage=83.4 %
  210 min: n=179 bias=162.7 mae=206.9 rmse=283.5 p10=-84.7 p90=494.0 baselineRmse=66.4 betterThanBaseline=false bandCoverage=82.7 %
  240 min: n=177 bias=165.5 mae=214.1 rmse=288.2 p10=-90.8 p90=494.0 baselineRmse=71.3 betterThanBaseline=false bandCoverage=83.1 %
[SLOW]
  30 min: n=34 bias=39.0 mae=39.0 rmse=41.5 p10=19.6 p90=52.1 baselineRmse=12.1 betterThanBaseline=false bandCoverage=100.0 %
  60 min: n=34 bias=113.3 mae=113.3 rmse=118.5 p10=62.9 p90=143.6 baselineRmse=23.4 betterThanBaseline=false bandCoverage=100.0 %
  90 min: n=34 bias=194.4 mae=194.4 rmse=201.5 p10=115.9 p90=239.9 baselineRmse=33.8 betterThanBaseline=false bandCoverage=100.0 %
  120 min: n=34 bias=281.0 mae=281.0 rmse=289.2 p10=178.1 p90=346.3 baselineRmse=42.7 betterThanBaseline=false bandCoverage=100.0 %
  150 min: n=34 bias=364.9 mae=364.9 rmse=372.1 p10=251.2 p90=424.5 baselineRmse=50.4 betterThanBaseline=false bandCoverage=100.0 %
  180 min: n=34 bias=423.9 mae=423.9 rmse=428.5 p10=333.9 p90=486.1 baselineRmse=56.7 betterThanBaseline=false bandCoverage=100.0 %
  210 min: n=34 bias=446.2 mae=446.2 rmse=448.4 p10=410.3 p90=503.5 baselineRmse=61.7 betterThanBaseline=false bandCoverage=100.0 %
  240 min: n=34 bias=451.3 mae=451.3 rmse=452.5 p10=411.6 p90=498.2 baselineRmse=65.6 betterThanBaseline=false bandCoverage=100.0 %
[FAST]
[NO_MEAL]
  30 min: n=157 bias=12.2 mae=17.2 rmse=28.4 p10=-9.3 p90=61.0 baselineRmse=11.3 betterThanBaseline=false bandCoverage=79.0 %
  60 min: n=155 bias=33.3 mae=46.9 rmse=77.7 p10=-24.3 p90=169.4 baselineRmse=22.4 betterThanBaseline=false bandCoverage=78.7 %
  90 min: n=153 bias=55.0 mae=77.3 rmse=128.1 p10=-38.3 p90=283.8 baselineRmse=33.1 betterThanBaseline=false bandCoverage=77.8 %
  120 min: n=151 bias=77.3 mae=108.2 rmse=179.4 p10=-51.6 p90=395.4 baselineRmse=43.2 betterThanBaseline=false bandCoverage=77.5 %
  150 min: n=149 bias=93.4 mae=132.7 rmse=216.7 p10=-64.9 p90=456.6 baselineRmse=52.5 betterThanBaseline=false bandCoverage=79.2 %
  180 min: n=147 bias=95.1 mae=142.5 rmse=223.4 p10=-75.9 p90=474.2 baselineRmse=60.7 betterThanBaseline=false bandCoverage=79.6 %
  210 min: n=145 bias=96.2 mae=150.8 rmse=228.2 p10=-85.0 p90=483.8 baselineRmse=67.5 betterThanBaseline=false bandCoverage=78.6 %
  240 min: n=143 bias=97.5 mae=157.7 rmse=232.6 p10=-91.3 p90=485.4 baselineRmse=72.5 betterThanBaseline=false bandCoverage=79.0 %
Predictive low, bound 70 mg/dL
Events 0, detected 0, recall n/a
Alerts 0, false alerts 0, per day 0.00
Meets release gate: false
""".trimStart('\n')
