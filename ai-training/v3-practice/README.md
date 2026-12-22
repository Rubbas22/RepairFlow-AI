# RepairFlow AI · V3 practice run

This is an AI-assisted practice benchmark. The blank student template is provided for a separate run with original questions. No customer records are needed.

## Reproduce the experiment

1. Open [RepairFlow_V3.ipynb](RepairFlow_V3.ipynb) in Google Colab. Leave STUDENT_MODE unchecked and run the three cells in order. The notebook includes the same [practice data](practice.csv).
2. The training cell fits four SGD classifiers from scratch on binary word and character features. Validation macro F1 selects a model. Validation also sets the temperature and rejection policy. No pretrained model is loaded.
3. The last cell exports TFLite, checks the predictions against the Python model and downloads an Android bundle. [train_v3.py](train_v3.py) is the standalone training stage. With NumPy, SciPy and scikit-learn installed, run `python train_v3.py practice.csv local-results` from this directory. The notebook handles conversion and graphs.

## Recorded Colab results

The 10,000 AI-assisted examples were grouped by pattern into 7,000 training, 1,480 validation and 1,520 test examples. The training code added 236 short supervised phrases to training only. The test split was inspected during development and reused across versions. Use a fresh unseen set for an independent assessment. The spelling variant “pockup” appears in training.

| Measure | Result |
|---|---:|
| All test questions classified correctly before rejection | 1,111 / 1,520 (73.09%) |
| Questions accepted | 945 / 1,520 (62.17%) |
| Correct among accepted | 833 / 945 (88.15%) |
| Incorrect among accepted | 112 |
| Rejected | 575 |

![Training, validation and test scores](reports/scores.png)

[Confusion matrix](reports/confusion.png) · [Per-intent results](reports/per_intent.json) · [Predictions](reports/predictions.csv) · [Settings and scores](reports/results.json) · [TFLite comparison](reports/parity.json)

The [Android assets](../../app/src/main/assets/repairflow_ai/) use 14,265 input features and 20 labels. V3 retains the rf_binary_v2 input format. Confidence is a classifier score. The app retrieves authorized repair records separately.

## Original student run

Fill [student_template.csv](student_template.csv) with original questions and the appropriate language. Keep paraphrases in the same group and split, use all 20 intents in each split and keep test examples unseen until final evaluation. Enable STUDENT_MODE, upload that file and rerun all cells. This excludes practice examples and training phrases. Record new scores separately.
